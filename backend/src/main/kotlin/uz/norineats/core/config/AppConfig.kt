package uz.norineats.core.config

data class AppConfig(
    val appEnv: String,
    val port: Int,
    val databaseUrl: String,
    val databaseUser: String,
    val databasePassword: String,
    val jwtSecret: String,
    val jwtIssuer: String,
    val adminUsername: String,
    val adminPassword: String,
    val telegramBotToken: String,
    val telegramWebhookSecret: String,
    val miniAppUrl: String,
) {
    val isLocal: Boolean = appEnv == "local" || appEnv == "dev"

    companion object {
        fun load(): AppConfig {
            return AppConfig(
                appEnv = env("APP_ENV", "local"),
                port = env("PORT", "8080").toInt(),
                databaseUrl = env("DATABASE_URL", "jdbc:postgresql://localhost:5432/norineats"),
                databaseUser = env("DATABASE_USER", "norineats"),
                databasePassword = env("DATABASE_PASSWORD", "norineats"),
                jwtSecret = env("JWT_SECRET", "change-me-to-a-long-random-secret"),
                jwtIssuer = env("JWT_ISSUER", "norineats"),
                adminUsername = env("ADMIN_USERNAME", "admin"),
                adminPassword = env("ADMIN_PASSWORD", "admin12345"),
                telegramBotToken = env("TELEGRAM_BOT_TOKEN", ""),
                telegramWebhookSecret = env("TELEGRAM_WEBHOOK_SECRET", "local-webhook-secret"),
                miniAppUrl = env("MINIAPP_URL", "http://localhost:5173"),
            )
        }

        private fun env(name: String, default: String): String =
            System.getenv(name)?.takeIf { it.isNotBlank() } ?: default
    }
}

