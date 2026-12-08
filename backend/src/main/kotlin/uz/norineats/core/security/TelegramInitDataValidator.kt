package uz.norineats.core.security

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import uz.norineats.core.errors.unauthorized
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

@Serializable
data class TelegramMiniAppUser(
    val id: Long,
    @SerialName("first_name") val firstName: String? = null,
    @SerialName("last_name") val lastName: String? = null,
    val username: String? = null,
    @SerialName("language_code") val languageCode: String? = null,
)

data class ValidatedTelegramInitData(
    val user: TelegramMiniAppUser,
    val authDate: Instant,
    val startParam: String?,
)

class TelegramInitDataValidator(
    private val botToken: String,
    private val maxAgeSeconds: Long = 60 * 60 * 24,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun validate(initData: String): ValidatedTelegramInitData {
        if (botToken.isBlank()) unauthorized("Telegram bot token is not configured.")

        val fields = parseQuery(initData)
        val receivedHash = fields["hash"] ?: unauthorized("Telegram initData hash is missing.")
        val authDateSeconds = fields["auth_date"]?.toLongOrNull()
            ?: unauthorized("Telegram initData auth_date is missing.")

        val age = Instant.now().epochSecond - authDateSeconds
        if (age < 0 || age > maxAgeSeconds) unauthorized("Telegram initData is stale.")

        val dataCheckString = fields
            .filterKeys { it != "hash" && it != "signature" }
            .toSortedMap()
            .entries
            .joinToString("\n") { "${it.key}=${it.value}" }

        val secretKey = hmacSha256(botToken, "WebAppData".toByteArray(StandardCharsets.UTF_8))
        val expectedHash = hmacSha256Hex(dataCheckString, secretKey)
        if (!constantTimeEquals(expectedHash, receivedHash)) unauthorized("Telegram initData is invalid.")

        val userJson = fields["user"] ?: unauthorized("Telegram initData user is missing.")
        val user = json.decodeFromString<TelegramMiniAppUser>(userJson)
        val startParam = fields["start_param"] ?: fields["tgWebAppStartParam"]
        return ValidatedTelegramInitData(user, Instant.ofEpochSecond(authDateSeconds), startParam)
    }

    private fun parseQuery(query: String): Map<String, String> =
        query.split("&")
            .filter { it.isNotBlank() && it.contains("=") }
            .associate { part ->
                val key = part.substringBefore("=")
                val value = part.substringAfter("=")
                decode(key) to decode(value)
            }

    private fun decode(value: String): String =
        URLDecoder.decode(value, StandardCharsets.UTF_8)

    private fun hmacSha256(data: String, key: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
    }

    private fun hmacSha256Hex(data: String, key: ByteArray): String =
        hmacSha256(data, key).joinToString("") { "%02x".format(it) }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var result = 0
        for (index in a.indices) result = result or (a[index].code xor b[index].code)
        return result == 0
    }
}

