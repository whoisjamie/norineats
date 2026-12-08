package uz.norineats.tools

import uz.norineats.core.config.AppConfig
import uz.norineats.core.database.DatabaseFactory
import uz.norineats.modules.admin.AdminRepository

fun main() {
    val config = AppConfig.load()
    try {
        DatabaseFactory.init(config)
        AdminRepository().seedInitialAdmin(config)
        seedDemoRows()
        println("Norin Eats demo data is ready.")
        println("Admin user: ${config.adminUsername}")
        println("Demo restaurant staff Telegram ID: 900001")
        println("Demo driver Telegram ID: 900002")
        println("Demo customer Telegram ID: 900003")
    } finally {
        DatabaseFactory.close()
    }
}

private fun seedDemoRows() {
    val sql = object {}.javaClass.classLoader
        .getResource("db/migration/V4__demo_seed_data.sql")
        ?.readText()
        ?: error("Demo seed SQL resource was not found.")

    DatabaseFactory.tx {
        sql.split(";")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .forEach { statement ->
                prepareStatement(statement).use { it.executeUpdate() }
            }
    }
}
