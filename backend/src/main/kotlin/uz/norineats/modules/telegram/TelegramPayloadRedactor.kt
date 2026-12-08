package uz.norineats.modules.telegram

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object TelegramPayloadRedactor {
    private val json = Json { ignoreUnknownKeys = true }

    fun redact(rawPayload: String): String =
        runCatching {
            redact(json.parseToJsonElement(rawPayload)).toString()
        }.getOrElse { "{}" }

    private fun redact(element: JsonElement): JsonElement =
        when (element) {
            is JsonObject -> JsonObject(
                element.mapValues { (key, value) ->
                    when (key) {
                        "contact" -> JsonObject(mapOf("redacted" to JsonPrimitive(true)))
                        "location" -> JsonObject(mapOf("redacted" to JsonPrimitive(true)))
                        "phone_number" -> JsonPrimitive("[redacted]")
                        else -> redact(value)
                    }
                },
            )
            is JsonArray -> JsonArray(element.map(::redact))
            else -> element
        }
}

