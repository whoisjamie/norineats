package uz.norineats.modules.orders

import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.uuid
import uz.norineats.core.errors.conflict
import uz.norineats.core.errors.notFound
import uz.norineats.core.errors.validationError
import uz.norineats.modules.catalog.CatalogRepository
import java.sql.Connection
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.util.UUID

class OrderRepository(
    private val catalogRepository: CatalogRepository,
    private val authorizationService: OrderActionAuthorizationService,
) {
    fun quote(request: OrderQuoteRequest): OrderQuoteDto {
        val restaurant = catalogRepository.getRestaurant(UUID.fromString(request.restaurantId))
        if (restaurant.status != "OPEN") validationError("Restaurant is not accepting orders.")
        if (request.items.isEmpty()) validationError("Cart is empty.")
        request.items.forEach {
            if (it.quantity <= 0) validationError("Item quantity must be positive.")
        }

        val itemIds = request.items.map { UUID.fromString(it.menuItemId) }
        val menuItems = catalogRepository.menuItemsByIds(itemIds)
        val lines = request.items.map { cartItem ->
            val id = UUID.fromString(cartItem.menuItemId)
            val item = menuItems[id] ?: notFound("Menu item not found.")
            if (item.restaurantId != request.restaurantId) validationError("Cart contains an item from another restaurant.")
            if (!item.isAvailable) validationError("${item.name} is not available.")
            QuoteLineDto(
                menuItemId = item.id,
                name = item.name,
                quantity = cartItem.quantity,
                unitPriceUzs = item.priceUzs,
                lineTotalUzs = item.priceUzs * cartItem.quantity,
            )
        }
        val subtotal = lines.sumOf { it.lineTotalUzs }
        val deliveryFee = if (request.deliveryMode == "PICKUP") 0 else restaurant.deliveryFeeUzs
        val warnings = buildList {
            if (subtotal < restaurant.minOrderUzs) {
                add("Minimum order is ${restaurant.minOrderUzs} UZS.")
            }
        }
        return OrderQuoteDto(
            restaurantId = restaurant.id,
            subtotalUzs = subtotal,
            deliveryFeeUzs = deliveryFee,
            totalUzs = subtotal + deliveryFee,
            minOrderUzs = restaurant.minOrderUzs,
            warnings = warnings,
            lines = lines,
        )
    }

    fun create(customerId: UUID, request: OrderCreateRequest): OrderDto = DatabaseFactory.tx {
        request.addressId?.let { authorizationService.run { requireAddressBelongsToCustomer(customerId, UUID.fromString(it)) } }
        val quote = quote(
            OrderQuoteRequest(
                restaurantId = request.restaurantId,
                addressId = request.addressId,
                deliveryMode = request.deliveryMode,
                items = request.items,
            ),
        )
        if (quote.warnings.isNotEmpty()) validationError("Order does not meet restaurant rules.", mapOf("minimumOrder" to quote.warnings.first()))

        val orderId = prepareStatement(
            """
            insert into orders (
                customer_id, restaurant_id, address_id, delivery_mode, payment_method,
                subtotal_uzs, delivery_fee_uzs, total_uzs, customer_note
            )
            values (?, ?, ?::uuid, ?, ?, ?, ?, ?, ?)
            returning id
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, customerId)
            stmt.setObject(2, UUID.fromString(request.restaurantId))
            stmt.setString(3, request.addressId)
            stmt.setString(4, normalizeDeliveryMode(request.deliveryMode))
            stmt.setString(5, "CASH")
            stmt.setInt(6, quote.subtotalUzs)
            stmt.setInt(7, quote.deliveryFeeUzs)
            stmt.setInt(8, quote.totalUzs)
            stmt.setString(9, request.customerNote)
            stmt.executeQuery().use { rs ->
                rs.next()
                rs.uuid("id")
            }
        }

        quote.lines.forEachIndexed { index, line ->
            val note = request.items.getOrNull(index)?.note
            prepareStatement(
                """
                insert into order_items (order_id, menu_item_id, name_snapshot, unit_price_uzs, quantity, line_total_uzs, note)
                values (?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
            ).use { stmt ->
                stmt.setObject(1, orderId)
                stmt.setObject(2, UUID.fromString(line.menuItemId))
                stmt.setString(3, line.name)
                stmt.setInt(4, line.unitPriceUzs)
                stmt.setInt(5, line.quantity)
                stmt.setInt(6, line.lineTotalUzs)
                stmt.setString(7, note)
                stmt.executeUpdate()
            }
        }

        insertStatusEvent(orderId, OrderStatus.AWAITING_RESTAURANT.name, customerId, "CUSTOMER_MINIAPP", "Order created.")
        insertCashRows(orderId, quote)
        findOrderInConnection(orderId, OrderRecipient.CUSTOMER)
    }

    fun listForCustomer(customerId: UUID): List<OrderDto> = DatabaseFactory.query {
        prepareStatement(baseOrderSql("where o.customer_id = ? order by o.created_at desc")).use { stmt ->
            stmt.setObject(1, customerId)
            stmt.executeQuery().use { rs -> collectOrders(rs, OrderRecipient.CUSTOMER) }
        }
    }

    fun getForCustomer(customerId: UUID, orderId: UUID): OrderDto = DatabaseFactory.query {
        authorizationService.run { requireCustomerOwnsOrder(customerId, orderId) }
        prepareStatement(baseOrderSql("where o.id = ? and o.customer_id = ?")).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setObject(2, customerId)
            stmt.executeQuery().use { rs ->
                val order = collectOrders(rs, OrderRecipient.CUSTOMER).firstOrNull() ?: notFound("Order not found.")
                order.copy(items = items(orderId), timeline = timeline(orderId))
            }
        }
    }

    fun listAdmin(status: String? = null): List<OrderDto> = DatabaseFactory.query {
        val where = if (status.isNullOrBlank()) "order by o.created_at desc limit 100" else "where o.status = ? order by o.created_at desc limit 100"
        prepareStatement(baseOrderSql(where)).use { stmt ->
            if (!status.isNullOrBlank()) stmt.setString(1, status)
            stmt.executeQuery().use { rs -> collectOrders(rs, OrderRecipient.ADMIN) }
        }
    }

    fun getAdmin(orderId: UUID): OrderDto = DatabaseFactory.query {
        prepareStatement(baseOrderSql("where o.id = ?")).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeQuery().use { rs ->
                val order = collectOrders(rs, OrderRecipient.ADMIN).firstOrNull() ?: notFound("Order not found.")
                order.copy(items = items(orderId), timeline = timeline(orderId))
            }
        }
    }

    fun getForRestaurantNotification(orderId: UUID): OrderDto = DatabaseFactory.query {
        prepareStatement(baseOrderSql("where o.id = ?")).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeQuery().use { rs ->
                val order = collectOrders(rs, OrderRecipient.RESTAURANT).firstOrNull() ?: notFound("Order not found.")
                order.copy(items = items(orderId), timeline = timeline(orderId))
            }
        }
    }

    fun updateStatus(orderId: UUID, newStatus: OrderStatus, actorUserId: UUID?, source: String, note: String?): OrderDto = DatabaseFactory.tx {
        val current = currentStatus(orderId)
        if (!OrderStateMachine.canMove(current, newStatus)) {
            conflict("Order cannot move from ${current.name} to ${newStatus.name}.")
        }
        prepareStatement("update orders set status = ?, updated_at = now() where id = ?").use { stmt ->
            stmt.setString(1, newStatus.name)
            stmt.setObject(2, orderId)
            stmt.executeUpdate()
        }
        insertStatusEvent(orderId, newStatus.name, actorUserId, source, note)
        if (newStatus == OrderStatus.DELIVERED) finalizeDeliveredOrderInConnection(orderId)
        findOrderInConnection(orderId, OrderRecipient.ADMIN)
    }

    fun assignDriver(orderId: UUID, driverId: UUID, adminId: UUID): OrderDto = DatabaseFactory.tx {
        val current = currentStatus(orderId)
        if (!OrderAssignmentPolicy.canAssignDriver(current)) {
            conflict("Driver cannot be assigned while order is ${current.name}.")
        }
        val driverActive = prepareStatement("select 1 from drivers where id = ? and status <> 'SUSPENDED'").use { stmt ->
            stmt.setObject(1, driverId)
            stmt.executeQuery().use { it.next() }
        }
        if (!driverActive) validationError("Driver is not active or does not exist.")
        prepareStatement(
            """
            insert into driver_assignments (order_id, driver_id, assigned_by_admin_id)
            values (?, ?, ?)
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setObject(2, driverId)
            stmt.setObject(3, adminId)
            stmt.executeUpdate()
        }
        prepareStatement("update orders set assigned_driver_id = ?, status = 'DRIVER_ASSIGNED', updated_at = now() where id = ?").use { stmt ->
            stmt.setObject(1, driverId)
            stmt.setObject(2, orderId)
            stmt.executeUpdate()
        }
        insertStatusEvent(orderId, OrderStatus.DRIVER_ASSIGNED.name, null, "ADMIN_PANEL", "Driver assigned.")
        findOrderInConnection(orderId, OrderRecipient.ADMIN)
    }

    fun updateStatusForRestaurant(userId: UUID, orderId: UUID, newStatus: OrderStatus, note: String?): OrderDto = DatabaseFactory.tx {
        authorizationService.run { requireRestaurantCanAct(userId, orderId) }
        updateStatusInConnection(orderId, newStatus, userId, "TELEGRAM_BOT", note, OrderRecipient.RESTAURANT)
    }

    fun updateStatusForDriver(userId: UUID, orderId: UUID, newStatus: OrderStatus, note: String?): OrderDto = DatabaseFactory.tx {
        authorizationService.run { requireDriverCanAct(userId, orderId) }
        updateStatusInConnection(orderId, newStatus, userId, "TELEGRAM_BOT", note, OrderRecipient.ASSIGNED_DRIVER)
    }

    fun finalizeDeliveredOrder(orderId: UUID): OrderDto = DatabaseFactory.tx {
        finalizeDeliveredOrderInConnection(orderId)
        findOrderInConnection(orderId, OrderRecipient.ADMIN)
    }

    fun updateStatusFromTelegramCallback(
        connection: Connection,
        userId: UUID,
        role: String,
        orderId: UUID,
        action: String,
    ): OrderDto {
        val targetStatus = when (action) {
            "RESTAURANT_ACCEPT" -> OrderStatus.PREPARING
            "RESTAURANT_REJECT" -> OrderStatus.RESTAURANT_REJECTED
            "READY_FOR_PICKUP" -> OrderStatus.READY_FOR_PICKUP
            "DRIVER_ACCEPT" -> OrderStatus.DRIVER_ACCEPTED
            "DRIVER_REJECT" -> OrderStatus.PROBLEM
            "TO_RESTAURANT" -> OrderStatus.TO_RESTAURANT
            "PICKED_UP" -> OrderStatus.PICKED_UP
            "ON_THE_WAY" -> OrderStatus.ON_THE_WAY
            "NEARBY" -> OrderStatus.NEARBY
            "DELIVERED" -> OrderStatus.DELIVERED
            "PROBLEM" -> OrderStatus.PROBLEM
            else -> validationError("Unknown callback action.")
        }

        val recipient = when {
            action.startsWith("RESTAURANT") || action == "READY_FOR_PICKUP" -> {
                if (role != "RESTAURANT_STAFF" && role != "ADMIN") validationError("Callback role does not match action.")
                if (role != "ADMIN") authorizationService.run { connection.requireRestaurantCanAct(userId, orderId) }
                OrderRecipient.RESTAURANT
            }
            action.startsWith("DRIVER") || action in setOf("TO_RESTAURANT", "PICKED_UP", "ON_THE_WAY", "NEARBY", "DELIVERED", "PROBLEM") -> {
                if (role != "DRIVER" && role != "ADMIN") validationError("Callback role does not match action.")
                if (role != "ADMIN") authorizationService.run { connection.requireDriverCanAct(userId, orderId) }
                OrderRecipient.ASSIGNED_DRIVER
            }
            else -> OrderRecipient.ADMIN
        }

        return connection.updateStatusInConnection(orderId, targetStatus, userId, "TELEGRAM_BOT", action, recipient)
    }

    fun listDrivers(): List<DriverDto> = DatabaseFactory.query {
        prepareStatement("select * from drivers order by status = 'ONLINE' desc, display_name").use { stmt ->
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            DriverDto(
                                id = rs.uuid("id").toString(),
                                userId = rs.uuid("user_id").toString(),
                                displayName = rs.getString("display_name"),
                                phone = rs.getString("phone"),
                                status = rs.getString("status"),
                                cashBalanceUzs = rs.getInt("cash_balance_uzs"),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun Connection.insertCashRows(orderId: UUID, quote: OrderQuoteDto) {
        prepareStatement(
            """
            insert into payments (order_id, method, status, amount_uzs)
            values (?, 'CASH', 'PENDING', ?)
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setInt(2, quote.totalUzs)
            stmt.executeUpdate()
        }
        prepareStatement(
            """
            insert into cash_ledger (order_id, direction, event_type, amount_uzs)
            values (?, 'CUSTOMER_TO_DRIVER', 'CUSTOMER_TO_DRIVER', ?)
            on conflict (order_id, event_type) where order_id is not null do nothing
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setInt(2, quote.totalUzs)
            stmt.executeUpdate()
        }
    }

    private fun Connection.updateStatusInConnection(
        orderId: UUID,
        newStatus: OrderStatus,
        actorUserId: UUID?,
        source: String,
        note: String?,
        recipient: OrderRecipient,
    ): OrderDto {
        val current = currentStatus(orderId)
        if (!OrderStateMachine.canMove(current, newStatus)) {
            conflict("Order cannot move from ${current.name} to ${newStatus.name}.")
        }
        prepareStatement("update orders set status = ?, updated_at = now() where id = ?").use { stmt ->
            stmt.setString(1, newStatus.name)
            stmt.setObject(2, orderId)
            stmt.executeUpdate()
        }
        insertStatusEvent(orderId, newStatus.name, actorUserId, source, note)
        if (newStatus == OrderStatus.DELIVERED) finalizeDeliveredOrderInConnection(orderId)
        return findOrderInConnection(orderId, recipient)
    }

    private fun Connection.finalizeDeliveredOrderInConnection(orderId: UUID) {
        val cash = prepareStatement(
            """
            select o.total_uzs, o.subtotal_uzs, o.delivery_fee_uzs, o.assigned_driver_id, o.payment_method
            from orders o
            where o.id = ?
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) notFound("Order not found.")
                CashFinalizationSnapshot(
                    totalUzs = rs.getInt("total_uzs"),
                    subtotalUzs = rs.getInt("subtotal_uzs"),
                    deliveryFeeUzs = rs.getInt("delivery_fee_uzs"),
                    driverId = rs.getObject("assigned_driver_id", UUID::class.java),
                    paymentMethod = rs.getString("payment_method"),
                )
            }
        }

        prepareStatement("update orders set delivered_at = coalesce(delivered_at, now()), updated_at = now() where id = ?").use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeUpdate()
        }

        if (cash.paymentMethod == "CASH") {
            prepareStatement("update payments set status = 'PAID', updated_at = now() where order_id = ? and method = 'CASH'").use { stmt ->
                stmt.setObject(1, orderId)
                stmt.executeUpdate()
            }
        }

        insertLedgerOnce(orderId, cash.driverId, null, "CUSTOMER_TO_DRIVER", "CUSTOMER_TO_DRIVER", cash.totalUzs)
        insertLedgerOnce(orderId, cash.driverId, null, "DRIVER_TO_RESTAURANT", "DRIVER_TO_RESTAURANT", cash.subtotalUzs)
        if (cash.deliveryFeeUzs > 0) {
            insertLedgerOnce(orderId, cash.driverId, null, "DRIVER_TO_ADMIN", "DRIVER_TO_ADMIN", cash.deliveryFeeUzs)
        }
        cash.driverId?.let { driverId ->
            val collected = sumDriverLedger(driverId, listOf("CUSTOMER_TO_DRIVER"))
            val owed = sumDriverLedger(driverId, listOf("DRIVER_TO_RESTAURANT", "DRIVER_TO_ADMIN"))
            prepareStatement(
                """
                update drivers
                set cash_balance_uzs = ?, updated_at = now()
                where id = ?
                """.trimIndent(),
            ).use { stmt ->
                stmt.setInt(1, collected - owed)
                stmt.setObject(2, driverId)
                stmt.executeUpdate()
            }
        }
    }

    private fun Connection.insertLedgerOnce(
        orderId: UUID,
        driverId: UUID?,
        restaurantId: UUID?,
        direction: String,
        eventType: String,
        amountUzs: Int,
    ) {
        prepareStatement(
            """
            insert into cash_ledger (order_id, driver_id, restaurant_id, direction, event_type, amount_uzs)
            values (?, ?, ?, ?, ?, ?)
            on conflict (order_id, event_type) where order_id is not null do nothing
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setObject(2, driverId)
            stmt.setObject(3, restaurantId)
            stmt.setString(4, direction)
            stmt.setString(5, eventType)
            stmt.setInt(6, amountUzs)
            stmt.executeUpdate()
        }
    }

    private fun Connection.sumDriverLedger(driverId: UUID, eventTypes: List<String>): Int {
        val placeholders = eventTypes.joinToString(",") { "?" }
        prepareStatement("select coalesce(sum(amount_uzs), 0) as amount from cash_ledger where driver_id = ? and event_type in ($placeholders)").use { stmt ->
            stmt.setObject(1, driverId)
            eventTypes.forEachIndexed { index, eventType -> stmt.setString(index + 2, eventType) }
            stmt.executeQuery().use { rs ->
                rs.next()
                return rs.getInt("amount")
            }
        }
    }

    private fun Connection.insertStatusEvent(orderId: UUID, status: String, actorUserId: UUID?, source: String, note: String?) {
        prepareStatement(
            """
            insert into order_status_events (order_id, status, actor_user_id, source, note)
            values (?, ?, ?, ?, ?)
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setString(2, status)
            stmt.setObject(3, actorUserId)
            stmt.setString(4, source)
            stmt.setString(5, note)
            stmt.executeUpdate()
        }
    }

    private fun Connection.currentStatus(orderId: UUID): OrderStatus {
        prepareStatement("select status from orders where id = ?").use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) notFound("Order not found.")
                return OrderStatus.valueOf(rs.getString("status"))
            }
        }
    }

    private fun Connection.findOrderInConnection(orderId: UUID, recipient: OrderRecipient): OrderDto {
        prepareStatement(baseOrderSql("where o.id = ?")).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeQuery().use { rs ->
                val order = collectOrders(rs, recipient).firstOrNull() ?: notFound("Order not found.")
                return order.copy(items = items(orderId), timeline = timeline(orderId))
            }
        }
    }

    private fun baseOrderSql(tail: String): String =
        """
        select
            o.*,
            r.name as restaurant_name,
            u.telegram_first_name,
            u.telegram_last_name,
            u.phone as customer_phone,
            a.label as address_label,
            a.telegram_location_lat,
            a.telegram_location_lng,
            a.manual_lat,
            a.manual_lng,
            r.full_phone_visible_to_restaurant,
            concat_ws(', ', v.name, a.mahalla, a.street, a.landmark, a.house_description) as address_text,
            d.display_name as driver_name
        from orders o
        join restaurants r on r.id = o.restaurant_id
        join users u on u.id = o.customer_id
        left join customer_addresses a on a.id = o.address_id
        left join villages v on v.id = a.village_id
        left join drivers d on d.id = o.assigned_driver_id
        $tail
        """.trimIndent()

    private fun collectOrders(rs: ResultSet, recipient: OrderRecipient): List<OrderDto> =
        buildList {
            while (rs.next()) {
                add(rs.toOrderDto(recipient))
            }
        }

    private fun ResultSet.toOrderDto(recipient: OrderRecipient): OrderDto {
        val first = getString("telegram_first_name")
        val last = getString("telegram_last_name")
        val phone = getString("customer_phone")
        val restaurantCanSeeFullPhone = getBoolean("full_phone_visible_to_restaurant")
        val canSeeSensitive = OrderPrivacy.canSeeSensitive(recipient, restaurantCanSeeFullPhone)
        val canSeeLocation = OrderPrivacy.canSeePreciseLocation(recipient, restaurantCanSeeFullPhone)
        val lat = getBigDecimal("telegram_location_lat") ?: getBigDecimal("manual_lat")
        val lng = getBigDecimal("telegram_location_lng") ?: getBigDecimal("manual_lng")
        return OrderDto(
            id = uuid("id").toString(),
            orderNumber = getLong("order_number"),
            customerId = uuid("customer_id").toString(),
            customerName = listOfNotNull(first, last).joinToString(" ").ifBlank { null },
            customerPhone = if (canSeeSensitive) phone else phone?.let(OrderPrivacy::maskPhone),
            restaurantId = uuid("restaurant_id").toString(),
            restaurantName = getString("restaurant_name"),
            addressId = getObject("address_id")?.toString(),
            addressLabel = getString("address_label"),
            addressText = getString("address_text"),
            assignedDriverId = getObject("assigned_driver_id")?.toString(),
            assignedDriverName = getString("driver_name"),
            status = getString("status"),
            deliveryMode = getString("delivery_mode"),
            paymentMethod = getString("payment_method"),
            subtotalUzs = getInt("subtotal_uzs"),
            deliveryFeeUzs = getInt("delivery_fee_uzs"),
            totalUzs = getInt("total_uzs"),
            customerNote = getString("customer_note"),
            createdAt = getObject("created_at", OffsetDateTime::class.java).toString(),
            deliveredAt = getObject("delivered_at", OffsetDateTime::class.java)?.toString(),
            deliveryLatitude = if (canSeeLocation) lat?.toDouble() else null,
            deliveryLongitude = if (canSeeLocation) lng?.toDouble() else null,
        )
    }

    private fun items(orderId: UUID): List<OrderItemDto> = DatabaseFactory.query {
        prepareStatement("select * from order_items where order_id = ? order by created_at").use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            OrderItemDto(
                                id = rs.uuid("id").toString(),
                                menuItemId = rs.getObject("menu_item_id")?.toString(),
                                name = rs.getString("name_snapshot"),
                                unitPriceUzs = rs.getInt("unit_price_uzs"),
                                quantity = rs.getInt("quantity"),
                                lineTotalUzs = rs.getInt("line_total_uzs"),
                                note = rs.getString("note"),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun timeline(orderId: UUID): List<OrderStatusEventDto> = DatabaseFactory.query {
        prepareStatement("select * from order_status_events where order_id = ? order by created_at").use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            OrderStatusEventDto(
                                status = rs.getString("status"),
                                source = rs.getString("source"),
                                note = rs.getString("note"),
                                createdAt = rs.getObject("created_at", OffsetDateTime::class.java).toString(),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun normalizeDeliveryMode(value: String): String =
        when (value) {
            "STANDARD", "SCHEDULED", "PICKUP" -> value
            else -> "EXPRESS"
        }
}

private data class CashFinalizationSnapshot(
    val totalUzs: Int,
    val subtotalUzs: Int,
    val deliveryFeeUzs: Int,
    val driverId: UUID?,
    val paymentMethod: String,
)
