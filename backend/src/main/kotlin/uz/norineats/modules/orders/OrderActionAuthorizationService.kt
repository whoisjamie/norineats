package uz.norineats.modules.orders

import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.errors.forbidden
import uz.norineats.core.errors.notFound
import java.sql.Connection
import java.util.UUID

class OrderActionAuthorizationService {
    fun requireCustomerOwnsOrder(customerId: UUID, orderId: UUID) = DatabaseFactory.query {
        requireCustomerOwnsOrder(customerId, orderId)
    }

    fun requireAddressBelongsToCustomer(customerId: UUID, addressId: UUID) = DatabaseFactory.query {
        requireAddressBelongsToCustomer(customerId, addressId)
    }

    fun requireActiveDriver(userId: UUID): UUID = DatabaseFactory.query {
        requireActiveDriver(userId)
    }

    fun requireSupportTicketAccess(userId: UUID, ticketId: UUID) = DatabaseFactory.query {
        requireSupportTicketAccess(userId, ticketId)
    }

    fun Connection.requireCustomerOwnsOrder(customerId: UUID, orderId: UUID) {
        val exists = prepareStatement("select 1 from orders where id = ? and customer_id = ?").use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setObject(2, customerId)
            stmt.executeQuery().use { it.next() }
        }
        if (!exists) notFound("Order not found.")
    }

    fun Connection.requireAddressBelongsToCustomer(customerId: UUID, addressId: UUID) {
        val exists = prepareStatement("select 1 from customer_addresses where id = ? and customer_id = ?").use { stmt ->
            stmt.setObject(1, addressId)
            stmt.setObject(2, customerId)
            stmt.executeQuery().use { it.next() }
        }
        if (!exists) forbidden("Address does not belong to this customer.")
    }

    fun Connection.requireRestaurantCanAct(userId: UUID, orderId: UUID) {
        val exists = prepareStatement(
            """
            select 1
            from orders o
            join restaurant_staff rs on rs.restaurant_id = o.restaurant_id
            where o.id = ? and rs.user_id = ? and rs.can_accept_orders = true
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setObject(2, userId)
            stmt.executeQuery().use { it.next() }
        }
        if (!exists) forbidden("Restaurant staff is not allowed to act on this order.")
    }

    fun Connection.requireDriverCanAct(userId: UUID, orderId: UUID): UUID {
        val driverId = prepareStatement(
            """
            select d.id
            from orders o
            join drivers d on d.id = o.assigned_driver_id
            where o.id = ? and d.user_id = ? and d.status <> 'SUSPENDED'
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setObject(2, userId)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.getObject("id", UUID::class.java) else null }
        }
        return driverId ?: forbidden("Driver is not assigned to this order.")
    }

    fun Connection.requireActiveDriver(userId: UUID): UUID {
        val driverId = prepareStatement(
            """
            select id
            from drivers
            where user_id = ? and status <> 'SUSPENDED'
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, userId)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.getObject("id", UUID::class.java) else null }
        }
        return driverId ?: forbidden("Driver account is not approved by admin.")
    }

    fun Connection.requireSupportTicketAccess(userId: UUID, ticketId: UUID) {
        val exists = prepareStatement(
            """
            select 1
            from support_tickets t
            left join orders o on o.id = t.order_id
            left join drivers d on d.id = coalesce(t.driver_id, o.assigned_driver_id)
            left join restaurant_staff rs on rs.restaurant_id = o.restaurant_id and rs.user_id = ?
            where t.id = ?
              and (
                t.customer_id = ?
                or d.user_id = ?
                or rs.user_id is not null
              )
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, userId)
            stmt.setObject(2, ticketId)
            stmt.setObject(3, userId)
            stmt.setObject(4, userId)
            stmt.executeQuery().use { it.next() }
        }
        if (!exists) forbidden("You are not allowed to access this support ticket.")
    }
}

enum class OrderRecipient {
    ADMIN,
    CUSTOMER,
    ASSIGNED_DRIVER,
    RESTAURANT,
}

