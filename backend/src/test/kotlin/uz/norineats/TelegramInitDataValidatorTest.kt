package uz.norineats

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import uz.norineats.core.errors.ApiException
import uz.norineats.core.security.TelegramInitDataValidator

class TelegramInitDataValidatorTest {
    @Test
    fun `accepts valid init data signed with Telegram WebApp HMAC`() {
        val botToken = "123456:test-token"
        val authDate = Instant.now().epochSecond
        val fields = linkedMapOf(
            "auth_date" to authDate.toString(),
            "query_id" to "AAHdF6IQAAAAAN0XohDhrOrc",
            "start_param" to "ref_12345",
            "user" to """{"id":42,"first_name":"Jamshid","username":"jamshid"}""",
        )
        val hash = telegramWebAppHash(botToken, fields)
        val initData = (fields + ("hash" to hash))
            .entries
            .joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }

        val result = TelegramInitDataValidator(botToken).validate(initData)

        assertEquals(42, result.user.id)
        assertEquals("Jamshid", result.user.firstName)
        assertEquals("ref_12345", result.startParam)
    }

    @Test
    fun `rejects invalid init data`() {
        val validator = TelegramInitDataValidator("123:token")
        assertFailsWith<ApiException> {
            validator.validate("auth_date=100&user=%7B%22id%22%3A1%7D&hash=bad")
        }
    }

    private fun telegramWebAppHash(botToken: String, fields: Map<String, String>): String {
        val dataCheckString = fields
            .toSortedMap()
            .entries
            .joinToString("\n") { "${it.key}=${it.value}" }
        val secret = hmacSha256(botToken, "WebAppData".toByteArray(StandardCharsets.UTF_8))
        return hmacSha256(dataCheckString, secret).joinToString("") { "%02x".format(it) }
    }

    private fun hmacSha256(data: String, key: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data.toByteArray(StandardCharsets.UTF_8))
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8)
}
