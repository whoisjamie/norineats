package uz.norineats

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import uz.norineats.modules.telegram.TelegramWebhookSecurity

class TelegramWebhookSecurityTest {
    @Test
    fun `accepts only matching path and header webhook secrets`() {
        assertTrue(TelegramWebhookSecurity.isValidSecret("secret", "secret", "secret"))
        assertFalse(TelegramWebhookSecurity.isValidSecret("secret", null, "secret"))
        assertFalse(TelegramWebhookSecurity.isValidSecret("wrong", "secret", "secret"))
        assertFalse(TelegramWebhookSecurity.isValidSecret("secret", "wrong", "secret"))
        assertFalse(TelegramWebhookSecurity.isValidSecret("secret", "secret", ""))
    }
}
