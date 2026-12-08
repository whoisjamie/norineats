package uz.norineats.modules.telegram

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import org.slf4j.LoggerFactory

class TelegramClient(private val botToken: String) {
    private val logger = LoggerFactory.getLogger(TelegramClient::class.java)
    private val json = Json { ignoreUnknownKeys = true }
    private val client = HttpClient(CIO) {
        install(ContentNegotiation) { json(json) }
    }

    suspend fun sendMessage(chatId: Long, text: String, replyMarkup: JsonElement? = null): Long? {
        if (botToken.isBlank()) {
            logger.info("Telegram token is empty; skipping sendMessage to {}: {}", chatId, text.take(120))
            return null
        }
        val response = client.post(api("sendMessage")) {
            contentType(ContentType.Application.Json)
            setBody(SendMessageRequest(chatId = chatId, text = text, replyMarkup = replyMarkup))
        }.body<TelegramApiResponse<TelegramMessage>>()
        if (!response.ok) error(response.description ?: "Telegram sendMessage failed.")
        return response.result?.messageId
    }

    suspend fun answerCallbackQuery(callbackQueryId: String, text: String?, showAlert: Boolean = false) {
        if (botToken.isBlank()) return
        client.post(api("answerCallbackQuery")) {
            contentType(ContentType.Application.Json)
            setBody(AnswerCallbackQueryRequest(callbackQueryId, text, showAlert))
        }.body<String>()
    }

    private fun api(method: String): String = "https://api.telegram.org/bot$botToken/$method"
}
