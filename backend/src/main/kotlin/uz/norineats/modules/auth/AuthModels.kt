package uz.norineats.modules.auth

import kotlinx.serialization.Serializable
import uz.norineats.modules.customer.UserDto

@Serializable
data class TelegramMiniAppAuthRequest(val initData: String)

@Serializable
data class DevTelegramAuthRequest(
    val telegramId: Long = 10001,
    val firstName: String = "Jamshid",
    val username: String? = "jamshid",
)

@Serializable
data class AuthResponse(
    val token: String,
    val user: UserDto,
    val needsOnboarding: Boolean,
)

@Serializable
data class AdminLoginRequest(val username: String, val password: String)

@Serializable
data class AdminAuthResponse(val token: String)

