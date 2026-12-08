package uz.norineats.modules.telegram

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.header
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import uz.norineats.core.config.AppConfig
import uz.norineats.core.errors.ApiException
import uz.norineats.core.errors.DataResponse

fun Route.telegramRoutes(config: AppConfig, botService: TelegramBotService) {
    post("/webhooks/telegram/{secret}") {
        val pathSecret = call.parameters["secret"]
        val headerSecret = call.request.header("X-Telegram-Bot-Api-Secret-Token")
        if (!TelegramWebhookSecurity.isValidSecret(pathSecret, headerSecret, config.telegramWebhookSecret)) {
            throw ApiException(HttpStatusCode.Forbidden, "FORBIDDEN", "Invalid Telegram webhook secret.")
        }
        botService.process(call.receiveText())
        call.respond(DataResponse(mapOf("ok" to true)))
    }
}

object TelegramWebhookSecurity {
    fun isValidSecret(pathSecret: String?, headerSecret: String?, expectedSecret: String): Boolean =
        expectedSecret.isNotBlank() && pathSecret == expectedSecret && headerSecret == expectedSecret
}
