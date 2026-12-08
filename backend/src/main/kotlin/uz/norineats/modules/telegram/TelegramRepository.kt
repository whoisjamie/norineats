package uz.norineats.modules.telegram

import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.uuid
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.UUID

class TelegramRepository {
    private val random = SecureRandom()

    fun logUpdate(updateId: Long, rawPayload: String): Boolean = DatabaseFactory.tx {
        prepareStatement(
            """
            insert into telegram_update_log (update_id, payload)
            values (?, ?::jsonb)
            on conflict (update_id) do nothing
            """.trimIndent(),
        ).use { stmt ->
            stmt.setLong(1, updateId)
            stmt.setString(2, rawPayload)
            stmt.executeUpdate() == 1
        }
    }

    fun beginUpdateProcessing(updateId: Long, rawPayload: String): Boolean = DatabaseFactory.tx {
        val redactedPayload = TelegramPayloadRedactor.redact(rawPayload)
        prepareStatement(
            """
            insert into telegram_update_log (update_id, payload, status, attempts, received_at, processing_started_at, processed_at)
            values (?, ?::jsonb, 'RECEIVED', 0, now(), null, null)
            on conflict (update_id) do nothing
            """.trimIndent(),
        ).use { stmt ->
            stmt.setLong(1, updateId)
            stmt.setString(2, redactedPayload)
            stmt.executeUpdate()
        }

        prepareStatement("select status, processing_started_at from telegram_update_log where update_id = ? for update").use { stmt ->
            stmt.setLong(1, updateId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) return@tx false
                val status = rs.getString("status")
                if (status == "PROCESSED") return@tx false
                val processingStartedAt = rs.getTimestamp("processing_started_at")?.toInstant()
                val processingIsFresh = status == "PROCESSING" &&
                    processingStartedAt != null &&
                    processingStartedAt.isAfter(Instant.now().minusSeconds(60 * 5))
                if (processingIsFresh) return@tx false
            }
        }

        prepareStatement(
            """
            update telegram_update_log
            set payload = ?::jsonb,
                status = 'PROCESSING',
                attempts = attempts + 1,
                error_message = null,
                processing_started_at = now()
            where update_id = ?
            """.trimIndent(),
        ).use { stmt ->
            stmt.setString(1, redactedPayload)
            stmt.setLong(2, updateId)
            stmt.executeUpdate()
        }
        true
    }

    fun markUpdateProcessed(updateId: Long) = DatabaseFactory.tx {
        prepareStatement(
            """
            update telegram_update_log
            set status = 'PROCESSED', processed_at = now(), error_message = null
            where update_id = ? and status = 'PROCESSING'
            """.trimIndent(),
        ).use { stmt ->
            stmt.setLong(1, updateId)
            stmt.executeUpdate()
        }
    }

    fun markUpdateFailed(updateId: Long, error: String) = DatabaseFactory.tx {
        prepareStatement(
            """
            update telegram_update_log
            set status = 'FAILED', error_message = ?, processed_at = null
            where update_id = ? and status = 'PROCESSING'
            """.trimIndent(),
        ).use { stmt ->
            stmt.setString(1, error.take(1000))
            stmt.setLong(2, updateId)
            stmt.executeUpdate()
        }
    }

    fun upsertSession(userId: UUID?, chatId: Long, roleContext: String, lastCommand: String?, lastMessageId: Long?) {
        DatabaseFactory.tx {
            prepareStatement(
                """
                insert into telegram_sessions (user_id, chat_id, role_context, last_command, last_message_id)
                values (?, ?, ?, ?, ?)
                on conflict (chat_id) do update set
                    user_id = excluded.user_id,
                    role_context = excluded.role_context,
                    last_command = excluded.last_command,
                    last_message_id = excluded.last_message_id,
                    updated_at = now()
                """.trimIndent(),
            ).use { stmt ->
                stmt.setObject(1, userId)
                stmt.setLong(2, chatId)
                stmt.setString(3, roleContext)
                stmt.setString(4, lastCommand)
                if (lastMessageId == null) stmt.setObject(5, null) else stmt.setLong(5, lastMessageId)
                stmt.executeUpdate()
            }
        }
    }

    fun logInbound(userId: UUID?, chatId: Long, messageId: Long, messageType: String, text: String?, payload: String) {
        DatabaseFactory.tx {
            prepareStatement(
                """
                insert into telegram_messages (user_id, chat_id, telegram_message_id, direction, message_type, text, payload)
                values (?, ?, ?, 'INBOUND', ?, ?, ?::jsonb)
                """.trimIndent(),
            ).use { stmt ->
                stmt.setObject(1, userId)
                stmt.setLong(2, chatId)
                stmt.setLong(3, messageId)
                stmt.setString(4, messageType)
                stmt.setString(5, text)
                stmt.setString(6, TelegramPayloadRedactor.redact(payload))
                stmt.executeUpdate()
            }
        }
    }

    fun createCallback(action: String, orderId: UUID?, allowedRole: String, userId: UUID? = null, sourceMessageId: Long? = null): String {
        val token = token()
        DatabaseFactory.tx {
            prepareStatement(
                """
                insert into telegram_callbacks (token, user_id, callback_data, action, order_id, allowed_role, source_message_id, expires_at)
                values (?, ?, ?, ?, ?, ?, ?, now() + interval '2 hours')
                """.trimIndent(),
            ).use { stmt ->
                stmt.setString(1, token)
                stmt.setObject(2, userId)
                stmt.setString(3, "ne:$token")
                stmt.setString(4, action)
                stmt.setObject(5, orderId)
                stmt.setString(6, allowedRole)
                if (sourceMessageId == null) stmt.setObject(7, null) else stmt.setLong(7, sourceMessageId)
                stmt.executeUpdate()
            }
        }
        return "ne:$token"
    }

    fun latestChatIdForUser(userId: UUID): Long? = DatabaseFactory.query {
        prepareStatement(
            """
            select chat_id
            from telegram_sessions
            where user_id = ?
            order by updated_at desc
            limit 1
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, userId)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong("chat_id") else null }
        }
    }

    fun restaurantStaffChatIds(restaurantId: UUID): List<Long> = DatabaseFactory.query {
        prepareStatement(
            """
            select s.chat_id
            from restaurant_staff rs
            join telegram_sessions s on s.user_id = rs.user_id
            where rs.restaurant_id = ? and rs.can_accept_orders = true
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, restaurantId)
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.getLong("chat_id"))
                }
            }
        }
    }

    fun <T> processCallback(
        tokenWithPrefix: String,
        userId: UUID,
        role: String,
        block: java.sql.Connection.(CallbackRecord) -> T,
    ): T? = DatabaseFactory.tx {
        val token = tokenWithPrefix.removePrefix("ne:")
        prepareStatement(
            """
            select * from telegram_callbacks
            where token = ? and status = 'PENDING'
            for update
            """.trimIndent(),
        ).use { stmt ->
            stmt.setString(1, token)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) return@tx null
                val allowedRole = rs.getString("allowed_role")
                if (allowedRole != role && role != "ADMIN") {
                    return@tx null
                }
                if (rs.getTimestamp("expires_at").toInstant().isBefore(Instant.now())) {
                    markCallback(token, "EXPIRED", "Callback expired.")
                    return@tx null
                }
                val record = CallbackRecord(
                    token = token,
                    action = rs.getString("action"),
                    orderId = rs.getObject("order_id")?.let { it as UUID },
                )
                val result = block(record)
                markCallback(token, "PROCESSED", null)
                result
            }
        }
    }

    private fun java.sql.Connection.markCallback(token: String, status: String, error: String?) {
        prepareStatement(
            """
            update telegram_callbacks
            set status = ?, error_message = ?, processed_at = now()
            where token = ?
            """.trimIndent(),
        ).use { stmt ->
            stmt.setString(1, status)
            stmt.setString(2, error)
            stmt.setString(3, token)
            stmt.executeUpdate()
        }
    }

    private fun token(): String {
        val bytes = ByteArray(18)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}

data class CallbackRecord(
    val token: String,
    val action: String,
    val orderId: UUID?,
)
