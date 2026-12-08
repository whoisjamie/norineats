package uz.norineats.modules.customer

import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.longOrNull
import uz.norineats.core.database.uuid
import uz.norineats.core.errors.notFound
import java.sql.Connection
import java.sql.ResultSet
import java.util.UUID

data class UserRecord(
    val id: UUID,
    val telegramId: Long?,
    val telegramUsername: String?,
    val firstName: String?,
    val lastName: String?,
    val phone: String?,
    val role: String,
    val language: String,
)

class UserRepository {
    fun findById(id: UUID): UserRecord? = DatabaseFactory.query {
        prepareStatement("select * from users where id = ?").use { stmt ->
            stmt.setObject(1, id)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.toUserRecord() else null }
        }
    }

    fun getById(id: UUID): UserRecord = findById(id) ?: notFound("User not found.")

    fun findByTelegramId(telegramId: Long): UserRecord? = DatabaseFactory.query {
        prepareStatement("select * from users where telegram_id = ?").use { stmt ->
            stmt.setLong(1, telegramId)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.toUserRecord() else null }
        }
    }

    fun upsertTelegramUser(
        telegramId: Long,
        username: String?,
        firstName: String?,
        lastName: String?,
        language: String?,
    ): UserRecord = DatabaseFactory.tx {
        prepareStatement(
            """
            insert into users (telegram_id, telegram_username, telegram_first_name, telegram_last_name, language)
            values (?, ?, ?, ?, ?)
            on conflict (telegram_id) do update set
                telegram_username = excluded.telegram_username,
                telegram_first_name = excluded.telegram_first_name,
                telegram_last_name = excluded.telegram_last_name,
                updated_at = now()
            returning *
            """.trimIndent(),
        ).use { stmt ->
            stmt.setLong(1, telegramId)
            stmt.setString(2, username)
            stmt.setString(3, firstName)
            stmt.setString(4, lastName)
            stmt.setString(5, normalizeLanguage(language))
            stmt.executeQuery().use { rs ->
                rs.next()
                rs.toUserRecord()
            }
        }
    }

    fun updateProfile(userId: UUID, request: UpdateProfileRequest): UserRecord = DatabaseFactory.tx {
        prepareStatement(
            """
            update users set
                language = coalesce(?, language),
                phone = coalesce(?, phone),
                updated_at = now()
            where id = ?
            returning *
            """.trimIndent(),
        ).use { stmt ->
            stmt.setString(1, request.language?.let(::normalizeLanguage))
            stmt.setString(2, request.phone)
            stmt.setObject(3, userId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) notFound("User not found.")
                rs.toUserRecord()
            }
        }
    }

    fun updatePhone(userId: UUID, phone: String): UserRecord = updateProfile(userId, UpdateProfileRequest(phone = phone))

    fun updateLanguage(userId: UUID, language: String): UserRecord =
        updateProfile(userId, UpdateProfileRequest(language = language))

    fun markRole(userId: UUID, role: String): UserRecord = DatabaseFactory.tx {
        prepareStatement("update users set role = ?, updated_at = now() where id = ? returning *").use { stmt ->
            stmt.setString(1, role)
            stmt.setObject(2, userId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) notFound("User not found.")
                rs.toUserRecord()
            }
        }
    }

    private fun normalizeLanguage(language: String?): String =
        if (language == "ru") "ru" else "uz"
}

fun ResultSet.toUserRecord(): UserRecord =
    UserRecord(
        id = uuid("id"),
        telegramId = longOrNull("telegram_id"),
        telegramUsername = getString("telegram_username"),
        firstName = getString("telegram_first_name"),
        lastName = getString("telegram_last_name"),
        phone = getString("phone"),
        role = getString("role"),
        language = getString("language"),
    )

fun UserRecord.toDto(): UserDto =
    UserDto(
        id = id.toString(),
        telegramId = telegramId,
        telegramUsername = telegramUsername,
        firstName = firstName,
        lastName = lastName,
        phone = phone,
        role = role,
        language = language,
    )

