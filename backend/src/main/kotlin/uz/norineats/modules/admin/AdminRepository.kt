package uz.norineats.modules.admin

import uz.norineats.core.config.AppConfig
import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.uuid
import uz.norineats.core.security.PasswordHasher
import java.util.UUID

data class AdminRecord(val id: UUID, val username: String, val passwordHash: String, val isActive: Boolean)

class AdminRepository {
    fun seedInitialAdmin(config: AppConfig) {
        DatabaseFactory.tx {
            prepareStatement(
                """
                insert into admin_users (username, password_hash)
                values (?, ?)
                on conflict (username) do nothing
                """.trimIndent(),
            ).use { stmt ->
                stmt.setString(1, config.adminUsername)
                stmt.setString(2, PasswordHasher.hash(config.adminPassword))
                stmt.executeUpdate()
            }
        }
    }

    fun findByUsername(username: String): AdminRecord? = DatabaseFactory.query {
        prepareStatement("select * from admin_users where username = ? and is_active = true").use { stmt ->
            stmt.setString(1, username)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) return@query null
                AdminRecord(
                    id = rs.uuid("id"),
                    username = rs.getString("username"),
                    passwordHash = rs.getString("password_hash"),
                    isActive = rs.getBoolean("is_active"),
                )
            }
        }
    }
}

