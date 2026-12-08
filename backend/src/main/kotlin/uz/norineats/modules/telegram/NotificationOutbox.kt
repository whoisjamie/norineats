package uz.norineats.modules.telegram

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.uuid
import java.time.OffsetDateTime
import java.util.UUID

data class PendingNotification(
    val id: UUID,
    val chatId: Long,
    val messageText: String,
    val replyMarkup: JsonElement?,
)

class NotificationOutboxRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val logger = LoggerFactory.getLogger(NotificationOutboxRepository::class.java)

    fun enqueueTelegram(chatId: Long?, userId: UUID?, orderId: UUID?, messageText: String, replyMarkupJson: String? = null) {
        DatabaseFactory.tx {
            prepareStatement(
                """
                insert into notification_outbox (chat_id, user_id, order_id, message_text, reply_markup)
                values (?, ?, ?, ?, ?::jsonb)
                """.trimIndent(),
            ).use { stmt ->
                if (chatId == null) stmt.setObject(1, null) else stmt.setLong(1, chatId)
                stmt.setObject(2, userId)
                stmt.setObject(3, orderId)
                stmt.setString(4, messageText)
                stmt.setString(5, replyMarkupJson)
                stmt.executeUpdate()
            }
        }
        logger.info("Notification enqueued channel=TELEGRAM chatPresent={} userId={} orderId={}", chatId != null, userId, orderId)
    }

    fun claimPending(limit: Int = 20): List<PendingNotification> = DatabaseFactory.tx {
        prepareStatement(
            """
            update notification_outbox
            set status = 'SENDING', locked_at = now()
            where id in (
                select id
                from notification_outbox
                where chat_id is not null
                  and (
                    (status = 'PENDING' and next_attempt_at <= now())
                    or (status = 'SENDING' and locked_at < now() - interval '5 minutes')
                  )
                order by created_at
                for update skip locked
                limit ?
            )
            returning id, chat_id, message_text, reply_markup::text as reply_markup
            """.trimIndent(),
        ).use { stmt ->
            stmt.setInt(1, limit)
            stmt.executeQuery().use { rs ->
                val claimed = buildList {
                    while (rs.next()) {
                        add(
                            PendingNotification(
                                id = rs.uuid("id"),
                                chatId = rs.getLong("chat_id"),
                                messageText = rs.getString("message_text"),
                                replyMarkup = rs.getString("reply_markup")?.let { json.parseToJsonElement(it) },
                            ),
                        )
                    }
                }
                if (claimed.isNotEmpty()) logger.info("Notification outbox claimed count={}", claimed.size)
                claimed
            }
        }
    }

    fun markSent(id: UUID, telegramMessageId: Long?) = DatabaseFactory.tx {
        prepareStatement(
            """
            update notification_outbox
            set status = 'SENT', sent_at = now(), locked_at = null, telegram_message_id = ?
            where id = ? and status = 'SENDING'
            """.trimIndent(),
        ).use { stmt ->
            if (telegramMessageId == null) stmt.setObject(1, null) else stmt.setLong(1, telegramMessageId)
            stmt.setObject(2, id)
            stmt.executeUpdate()
        }
        logger.info("Notification sent outboxId={} telegramMessageId={}", id, telegramMessageId)
    }

    fun markFailed(id: UUID, error: String) = DatabaseFactory.tx {
        prepareStatement(
            """
            update notification_outbox set
                attempts = attempts + 1,
                last_error = ?,
                locked_at = null,
                next_attempt_at = now() + interval '30 seconds',
                status = case when attempts + 1 >= 5 then 'FAILED' else 'PENDING' end
            where id = ? and status = 'SENDING'
            """.trimIndent(),
        ).use { stmt ->
            stmt.setString(1, error.take(1000))
            stmt.setObject(2, id)
            stmt.executeUpdate()
        }
        logger.warn("Notification send failed outboxId={} error={}", id, error.take(300))
    }
}

class NotificationWorker(
    private val repository: NotificationOutboxRepository,
    private val telegramClient: TelegramClient,
) {
    private val logger = LoggerFactory.getLogger(NotificationWorker::class.java)
    private var job: Job? = null

    fun start() {
        logger.info("Notification worker started")
        job = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            while (true) {
                flushOnce()
                delay(3000)
            }
        }
    }

    fun stop() {
        logger.info("Notification worker stopping")
        job?.cancel()
    }

    suspend fun flushOnce() {
        repository.claimPending().forEach { pending ->
            try {
                val telegramMessageId = telegramClient.sendMessage(pending.chatId, pending.messageText, pending.replyMarkup)
                repository.markSent(pending.id, telegramMessageId)
            } catch (error: Throwable) {
                repository.markFailed(pending.id, error.message ?: "Telegram send failed")
            }
        }
    }
}
