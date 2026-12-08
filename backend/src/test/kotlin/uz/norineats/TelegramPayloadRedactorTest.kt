package uz.norineats

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import uz.norineats.modules.telegram.TelegramPayloadRedactor

class TelegramPayloadRedactorTest {
    @Test
    fun `redacts contact phone and location from raw Telegram payloads`() {
        val payload = """
            {
              "update_id": 1001,
              "message": {
                "contact": {
                  "phone_number": "+998901234567",
                  "first_name": "Jamshid"
                },
                "location": {
                  "latitude": 40.9988,
                  "longitude": 71.6726
                }
              }
            }
        """.trimIndent()

        val redacted = TelegramPayloadRedactor.redact(payload)

        assertTrue(redacted.contains("redacted"))
        assertFalse(redacted.contains("+998901234567"))
        assertFalse(redacted.contains("40.9988"))
        assertFalse(redacted.contains("71.6726"))
    }
}
