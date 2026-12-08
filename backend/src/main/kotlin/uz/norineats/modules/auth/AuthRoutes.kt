package uz.norineats.modules.auth

import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import uz.norineats.core.config.AppConfig
import uz.norineats.core.errors.ApiException
import uz.norineats.core.errors.DataResponse
import uz.norineats.core.errors.unauthorized
import uz.norineats.core.security.JwtService
import uz.norineats.core.security.PasswordHasher
import uz.norineats.core.security.TelegramInitDataValidator
import uz.norineats.modules.admin.AdminRepository
import uz.norineats.modules.customer.UserRepository
import uz.norineats.modules.customer.toDto

fun Route.authRoutes(
    config: AppConfig,
    jwtService: JwtService,
    telegramInitDataValidator: TelegramInitDataValidator,
    userRepository: UserRepository,
    adminRepository: AdminRepository,
) {
    post("/api/auth/telegram-miniapp") {
        val request = call.receive<TelegramMiniAppAuthRequest>()
        val validated = telegramInitDataValidator.validate(request.initData)
        val user = userRepository.upsertTelegramUser(
            telegramId = validated.user.id,
            username = validated.user.username,
            firstName = validated.user.firstName,
            lastName = validated.user.lastName,
            language = validated.user.languageCode,
        )
        call.respond(
            DataResponse(
                AuthResponse(
                    token = jwtService.userToken(user.id, user.role),
                    user = user.toDto(),
                    needsOnboarding = user.phone.isNullOrBlank(),
                ),
            ),
        )
    }

    post("/api/auth/dev-telegram") {
        if (!config.isLocal) throw ApiException(HttpStatusCode.NotFound, "NOT_FOUND", "Resource not found.")
        val request = call.receive<DevTelegramAuthRequest>()
        val user = userRepository.upsertTelegramUser(
            telegramId = request.telegramId,
            username = request.username,
            firstName = request.firstName,
            lastName = null,
            language = "uz",
        )
        call.respond(
            DataResponse(
                AuthResponse(
                    token = jwtService.userToken(user.id, user.role),
                    user = user.toDto(),
                    needsOnboarding = user.phone.isNullOrBlank(),
                ),
            ),
        )
    }

    post("/api/admin/auth/login") {
        val request = call.receive<AdminLoginRequest>()
        val admin = adminRepository.findByUsername(request.username) ?: unauthorized("Invalid admin credentials.")
        if (!PasswordHasher.verify(request.password, admin.passwordHash)) unauthorized("Invalid admin credentials.")
        call.respond(DataResponse(AdminAuthResponse(jwtService.adminToken(admin.id))))
    }
}

