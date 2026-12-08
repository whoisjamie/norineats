package uz.norineats.modules.orders

import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.uuid
import java.util.UUID

class DriverRepository {
    fun ensureDriver(userId: UUID, displayName: String, phone: String?): DriverDto = DatabaseFactory.tx {
        prepareStatement(
            """
            insert into drivers (user_id, display_name, phone)
            values (?, ?, ?)
            on conflict (user_id) do update set
                display_name = excluded.display_name,
                phone = coalesce(excluded.phone, drivers.phone),
                updated_at = now()
            returning *
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, userId)
            stmt.setString(2, displayName)
            stmt.setString(3, phone)
            stmt.executeQuery().use { rs ->
                rs.next()
                DriverDto(
                    id = rs.uuid("id").toString(),
                    userId = rs.uuid("user_id").toString(),
                    displayName = rs.getString("display_name"),
                    phone = rs.getString("phone"),
                    status = rs.getString("status"),
                    cashBalanceUzs = rs.getInt("cash_balance_uzs"),
                )
            }
        }
    }

    fun setStatus(userId: UUID, status: String) {
        DatabaseFactory.tx {
            prepareStatement("update drivers set status = ?, updated_at = now() where user_id = ?").use { stmt ->
                stmt.setString(1, status)
                stmt.setObject(2, userId)
                stmt.executeUpdate()
            }
        }
    }

    fun findByUserId(userId: UUID): DriverDto? = DatabaseFactory.query {
        prepareStatement("select * from drivers where user_id = ?").use { stmt ->
            stmt.setObject(1, userId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) return@query null
                DriverDto(
                    id = rs.uuid("id").toString(),
                    userId = rs.uuid("user_id").toString(),
                    displayName = rs.getString("display_name"),
                    phone = rs.getString("phone"),
                    status = rs.getString("status"),
                    cashBalanceUzs = rs.getInt("cash_balance_uzs"),
                )
            }
        }
    }

    fun saveLocation(userId: UUID, orderId: UUID?, latitude: Double, longitude: Double, source: String) {
        val driver = findByUserId(userId) ?: return
        DatabaseFactory.tx {
            prepareStatement(
                """
                insert into driver_locations (driver_id, order_id, latitude, longitude, source)
                values (?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use { stmt ->
                stmt.setObject(1, UUID.fromString(driver.id))
                stmt.setObject(2, orderId)
                stmt.setDouble(3, latitude)
                stmt.setDouble(4, longitude)
                stmt.setString(5, source)
                stmt.executeUpdate()
            }
        }
    }
}

