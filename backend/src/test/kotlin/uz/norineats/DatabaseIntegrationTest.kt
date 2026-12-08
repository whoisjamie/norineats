package uz.norineats

import io.ktor.http.HttpStatusCode
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.TestInstance
import org.testcontainers.containers.PostgreSQLContainer
import uz.norineats.core.config.AppConfig
import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.errors.ApiException
import uz.norineats.modules.admin.AdminRepository
import uz.norineats.modules.admin.AdminOpsRepository
import uz.norineats.modules.admin.CreateAdminOrderNoteRequest
import uz.norineats.modules.catalog.CatalogRepository
import uz.norineats.modules.orders.AssignDriverRequest
import uz.norineats.modules.orders.CartItemRequest
import uz.norineats.modules.orders.OrderActionAuthorizationService
import uz.norineats.modules.orders.OrderCreateRequest
import uz.norineats.modules.orders.OrderRecipient
import uz.norineats.modules.orders.OrderRepository
import uz.norineats.modules.orders.OrderStatus
import uz.norineats.modules.orders.OrderStatusEventDto
import uz.norineats.modules.orders.UpdateOrderStatusRequest
import uz.norineats.modules.support.CreateSupportMessageRequest
import uz.norineats.modules.support.CreateSupportTicketRequest
import uz.norineats.modules.support.SupportRepository
import uz.norineats.modules.telegram.NotificationOutboxRepository
import uz.norineats.modules.telegram.TelegramRepository
import java.util.UUID
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DatabaseIntegrationTest {
    private var postgres: PostgreSQLContainer<*>? = null
    private lateinit var orderRepository: OrderRepository
    private lateinit var supportRepository: SupportRepository
    private lateinit var telegramRepository: TelegramRepository
    private lateinit var outboxRepository: NotificationOutboxRepository
    private lateinit var adminOpsRepository: AdminOpsRepository
    private val authorizationService = OrderActionAuthorizationService()

    @BeforeAll
    fun startDatabase() {
        assumeTrue(
            System.getenv("RUN_DB_INTEGRATION_TESTS") == "true",
            "Set RUN_DB_INTEGRATION_TESTS=true to run PostgreSQL integration tests.",
        )

        val container = PostgreSQLContainer("postgres:16-alpine")
        runCatching { container.start() }
            .getOrElse {
                throw AssertionError(
                    "Docker daemon is required when RUN_DB_INTEGRATION_TESTS=true. " +
                        "Start Docker Desktop or another Docker daemon, then rerun the DB integration suite.",
                    it,
                )
            }
        postgres = container

        val config = AppConfig(
            appEnv = "test",
            port = 0,
            databaseUrl = container.jdbcUrl,
            databaseUser = container.username,
            databasePassword = container.password,
            jwtSecret = "test-secret-test-secret-test-secret",
            jwtIssuer = "norineats-test",
            adminUsername = "admin",
            adminPassword = "admin12345",
            telegramBotToken = "123456:test-token",
            telegramWebhookSecret = "test-webhook-secret",
            miniAppUrl = "http://localhost:5173",
        )
        DatabaseFactory.close()
        DatabaseFactory.init(config)
        AdminRepository().seedInitialAdmin(config)

        orderRepository = OrderRepository(CatalogRepository(), authorizationService)
        supportRepository = SupportRepository()
        telegramRepository = TelegramRepository()
        outboxRepository = NotificationOutboxRepository()
        adminOpsRepository = AdminOpsRepository()
    }

    @AfterAll
    fun stopDatabase() {
        DatabaseFactory.close()
        postgres?.stop()
    }

    @Test
    fun `fresh database migrations run through all versions and expose hardening columns`() {
        val migrations = scalar<Long>("select count(*) from flyway_schema_history where success = true")
        val deliveredAtExists = scalar<Boolean>(
            """
            select exists (
                select 1 from information_schema.columns
                where table_name = 'orders' and column_name = 'delivered_at'
            )
            """.trimIndent(),
        )
        val callbackTokenIndexExists = scalar<Boolean>(
            "select exists (select 1 from pg_indexes where indexname = 'idx_telegram_callbacks_token_status')",
        )
        val menuItems = scalar<Long>("select count(*) from menu_items")
        val demoDriver = scalar<Long>("select count(*) from drivers where user_id = '50000000-0000-0000-0000-000000000002'")

        assertTrue(migrations >= 5)
        assertTrue(deliveredAtExists)
        assertTrue(callbackTokenIndexExists)
        assertTrue(menuItems >= 8)
        assertEquals(1, demoDriver)
    }

    @Test
    fun `restaurant staff cannot act on another restaurant order`() {
        val restaurantA = insertRestaurant()
        val restaurantB = insertRestaurant()
        val staffUser = insertUser("RESTAURANT_STAFF")
        insertRestaurantStaff(restaurantA, staffUser)
        val customer = insertUser("CUSTOMER")
        val address = insertAddress(customer)
        val order = insertOrder(customer, restaurantB, address, OrderStatus.AWAITING_RESTAURANT)

        val error = assertFailsWith<ApiException> {
            orderRepository.updateStatusForRestaurant(staffUser, order, OrderStatus.PREPARING, null)
        }

        assertEquals(HttpStatusCode.Forbidden, error.status)
    }

    @Test
    fun `driver cannot act on unassigned order`() {
        val restaurant = insertRestaurant()
        val customer = insertUser("CUSTOMER")
        val address = insertAddress(customer)
        val driverUser = insertUser("DRIVER")
        insertDriver(driverUser)
        val order = insertOrder(customer, restaurant, address, OrderStatus.DRIVER_ASSIGNED)

        val error = assertFailsWith<ApiException> {
            orderRepository.updateStatusForDriver(driverUser, order, OrderStatus.DRIVER_ACCEPTED, null)
        }

        assertEquals(HttpStatusCode.Forbidden, error.status)
    }

    @Test
    fun `customer cannot use another customer's address id`() {
        val restaurant = insertRestaurant()
        val menuItem = insertMenuItem(restaurant, priceUzs = 40_000)
        val customerA = insertUser("CUSTOMER")
        val customerB = insertUser("CUSTOMER")
        val addressB = insertAddress(customerB)

        val error = assertFailsWith<ApiException> {
            orderRepository.create(
                customerA,
                OrderCreateRequest(
                    restaurantId = restaurant.toString(),
                    addressId = addressB.toString(),
                    items = listOf(CartItemRequest(menuItem.toString(), quantity = 1)),
                ),
            )
        }

        assertEquals(HttpStatusCode.Forbidden, error.status)
    }

    @Test
    fun `customer cannot append to another customer's support ticket`() {
        val customerA = insertUser("CUSTOMER")
        val customerB = insertUser("CUSTOMER")
        val ticket = supportRepository.createTicket(customerA, CreateSupportTicketRequest(reason = "MANZIL", message = "Help"))

        val error = assertFailsWith<ApiException> {
            authorizationService.requireSupportTicketAccess(customerB, UUID.fromString(ticket.id))
        }

        assertEquals(HttpStatusCode.Forbidden, error.status)
    }

    @Test
    fun `admin cannot assign driver to terminal or problem orders`() {
        val driver = insertDriver(insertUser("DRIVER"))
        val admin = insertAdmin()
        listOf(
            OrderStatus.DELIVERED,
            OrderStatus.CANCELLED,
            OrderStatus.RESTAURANT_REJECTED,
            OrderStatus.PROBLEM,
        ).forEach { status ->
            val order = insertOrder(insertUser("CUSTOMER"), insertRestaurant(), null, status)

            val error = assertFailsWith<ApiException> {
                orderRepository.assignDriver(order, driver, admin)
            }

            assertEquals(HttpStatusCode.Conflict, error.status)
        }
    }

    @Test
    fun `duplicate failed Telegram update remains retryable and processed duplicate is ignored`() {
        assertTrue(telegramRepository.beginUpdateProcessing(10_001, """{"update_id":10001,"message":{"text":"first"}}"""))
        telegramRepository.markUpdateFailed(10_001, "boom")

        assertTrue(telegramRepository.beginUpdateProcessing(10_001, """{"update_id":10001,"message":{"text":"retry"}}"""))
        telegramRepository.markUpdateProcessed(10_001)
        assertFalse(telegramRepository.beginUpdateProcessing(10_001, """{"update_id":10001,"message":{"text":"duplicate"}}"""))

        val row = queryOne("select status, attempts, error_message from telegram_update_log where update_id = 10001")
        assertEquals("PROCESSED", row["status"])
        assertEquals(2, row["attempts"])
        assertNull(row["error_message"])
    }

    @Test
    fun `callback token is not burned before successful business action`() {
        val restaurant = insertRestaurant()
        val staffUser = insertUser("RESTAURANT_STAFF")
        insertRestaurantStaff(restaurant, staffUser)
        val order = insertOrder(insertUser("CUSTOMER"), restaurant, null, OrderStatus.AWAITING_RESTAURANT)
        val token = telegramRepository.createCallback("RESTAURANT_ACCEPT", order, "RESTAURANT_STAFF")

        val error = assertFailsWith<ApiException> {
            telegramRepository.processCallback(token, staffUser, "RESTAURANT_STAFF") {
                throw ApiException(HttpStatusCode.Conflict, "CONFLICT", "Business action failed.")
            }
        }
        assertEquals(HttpStatusCode.Conflict, error.status)
        assertEquals("PENDING", scalar<String>("select status from telegram_callbacks where callback_data = '$token'"))

        val orderAfterRetry = telegramRepository.processCallback(token, staffUser, "RESTAURANT_STAFF") { record ->
            orderRepository.updateStatusFromTelegramCallback(this, staffUser, "RESTAURANT_STAFF", record.orderId!!, record.action)
        }
        assertNotNull(orderAfterRetry)
        assertEquals("PROCESSED", scalar<String>("select status from telegram_callbacks where callback_data = '$token'"))
    }

    @Test
    fun `notification outbox row claiming prevents concurrent duplicate workers`() {
        repeat(3) { index ->
            outboxRepository.enqueueTelegram(99_000L + index, null, null, "Message $index")
        }

        val claimed = mutableListOf<UUID>()
        val workers = List(4) {
            thread {
                outboxRepository.claimPending(limit = 3).forEach { pending ->
                    synchronized(claimed) { claimed.add(pending.id) }
                }
            }
        }
        workers.forEach { it.join() }

        assertEquals(3, claimed.distinct().size)
        assertEquals(3, scalar<Long>("select count(*) from notification_outbox where status = 'SENDING'"))
    }

    @Test
    fun `delivered cash settlement is exactly once`() {
        val driver = insertDriver(insertUser("DRIVER"))
        val order = insertOrder(insertUser("CUSTOMER"), insertRestaurant(), null, OrderStatus.ON_THE_WAY, assignedDriverId = driver)
        insertPayment(order, 87_000)

        orderRepository.updateStatus(order, OrderStatus.DELIVERED, null, "ADMIN_PANEL", null)
        orderRepository.finalizeDeliveredOrder(order)

        assertEquals("PAID", scalar<String>("select status from payments where order_id = '$order'"))
        assertEquals(1, scalar<Long>("select count(*) from cash_ledger where order_id = '$order' and event_type = 'CUSTOMER_TO_DRIVER'"))
        assertEquals(1, scalar<Long>("select count(*) from cash_ledger where order_id = '$order' and event_type = 'DRIVER_TO_RESTAURANT'"))
        assertEquals(1, scalar<Long>("select count(*) from cash_ledger where order_id = '$order' and event_type = 'DRIVER_TO_ADMIN'"))
        assertEquals(0, scalar<Int>("select cash_balance_uzs from drivers where id = '$driver'"))
    }

    @Test
    fun `restaurant phone is masked unless full phone visibility is enabled`() {
        val restaurant = insertRestaurant(fullPhoneVisible = false)
        val customer = insertUser("CUSTOMER", phone = "+998901234567")
        val order = insertOrder(customer, restaurant, insertAddress(customer), OrderStatus.AWAITING_RESTAURANT)

        val masked = orderRepository.getForRestaurantNotification(order)
        assertEquals("+998 *** ** **", masked.customerPhone)
        assertNull(masked.deliveryLatitude)

        setRestaurantFullPhoneVisible(restaurant, true)
        val full = orderRepository.getForRestaurantNotification(order)
        assertEquals("+998901234567", full.customerPhone)
        assertNotNull(full.deliveryLatitude)
    }

    @Test
    fun `assigned driver sees full phone and delivery location`() {
        val driver = insertDriver(insertUser("DRIVER"))
        val restaurant = insertRestaurant()
        val customer = insertUser("CUSTOMER", phone = "+998901234567")
        val address = insertAddress(customer)
        val order = insertOrder(customer, restaurant, address, OrderStatus.DRIVER_ASSIGNED, assignedDriverId = driver)

        val driverView = findOrder(order, OrderRecipient.ASSIGNED_DRIVER)

        assertEquals("+998901234567", driverView["customer_phone"])
        assertNotNull(driverView["delivery_latitude"])
        assertNotNull(driverView["delivery_longitude"])
    }

    @Test
    fun `invalid state transitions return conflict status`() {
        val order = insertOrder(insertUser("CUSTOMER"), insertRestaurant(), null, OrderStatus.DELIVERED)

        val error = assertFailsWith<ApiException> {
            orderRepository.updateStatus(order, OrderStatus.ON_THE_WAY, null, "ADMIN_PANEL", null)
        }

        assertEquals(HttpStatusCode.Conflict, error.status)
    }

    @Test
    fun `business validation failures return unprocessable entity status`() {
        val restaurant = insertRestaurant()

        val error = assertFailsWith<ApiException> {
            orderRepository.quote(
                uz.norineats.modules.orders.OrderQuoteRequest(
                    restaurantId = restaurant.toString(),
                    items = emptyList(),
                ),
            )
        }

        assertEquals(HttpStatusCode.UnprocessableEntity, error.status)
    }

    @Test
    fun `admin correction note creates order note and audit event`() {
        val admin = insertAdmin()
        val order = insertOrder(insertUser("CUSTOMER"), insertRestaurant(), null, OrderStatus.AWAITING_RESTAURANT)

        val note = adminOpsRepository.addOrderNote(
            order,
            admin,
            CreateAdminOrderNoteRequest(noteType = "CORRECTION", note = "Customer paid 2,000 UZS less; operator approved."),
        )

        assertEquals("CORRECTION", note.noteType)
        assertEquals(1, scalar<Long>("select count(*) from admin_order_notes where order_id = '$order'"))
        assertEquals(1, scalar<Long>("select count(*) from audit_events where entity_type = 'ORDER' and entity_id = '$order' and action = 'ORDER_CORRECTION'"))
    }

    @Test
    fun `daily report and driver cash summary include delivered cash order`() {
        val driver = insertDriver(insertUser("DRIVER"))
        val order = insertOrder(insertUser("CUSTOMER"), insertRestaurant(), null, OrderStatus.ON_THE_WAY, assignedDriverId = driver)
        insertPayment(order, 87_000)
        orderRepository.updateStatus(order, OrderStatus.DELIVERED, null, "ADMIN_PANEL", null)

        val report = adminOpsRepository.dailyReport(java.time.LocalDate.now())
        val summary = adminOpsRepository.driverCashSummaries().first { it.driverId == driver.toString() }

        assertTrue(report.deliveredOrders >= 1)
        assertTrue(report.deliveryFeesUzs >= 15_000)
        assertTrue(report.cashCollectedUzs >= 87_000)
        assertEquals(1, summary.deliveredCashOrders)
        assertEquals(87_000, summary.cashCollectedUzs)
        assertEquals(15_000, summary.deliveryFeesUzs)
    }

    private fun insertUser(role: String, phone: String = "+998900000000"): UUID = insertReturningId(
        """
        insert into users (telegram_id, telegram_first_name, phone, role)
        values (?, 'Test', ?, ?)
        returning id
        """.trimIndent(),
        System.nanoTime(),
        phone,
        role,
    )

    private fun insertAdmin(): UUID = insertReturningId(
        """
        insert into admin_users (username, password_hash)
        values (?, 'test-hash')
        returning id
        """.trimIndent(),
        "admin-${UUID.randomUUID()}",
    )

    private fun insertRestaurant(fullPhoneVisible: Boolean = false): UUID = insertReturningId(
        """
        insert into restaurants (name, slug, village_id, address, phone, full_phone_visible_to_restaurant)
        values (?, ?, '10000000-0000-0000-0000-000000000001', 'Test address', '+998901112233', ?)
        returning id
        """.trimIndent(),
        "Test Restaurant",
        "test-${UUID.randomUUID()}",
        fullPhoneVisible,
    )

    private fun insertRestaurantStaff(restaurantId: UUID, userId: UUID) {
        execute(
            """
            insert into restaurant_staff (restaurant_id, user_id, can_accept_orders)
            values (?, ?, true)
            """.trimIndent(),
            restaurantId,
            userId,
        )
    }

    private fun insertDriver(userId: UUID): UUID = insertReturningId(
        """
        insert into drivers (user_id, display_name, phone, status)
        values (?, 'Test Driver', '+998900000001', 'OFFLINE')
        returning id
        """.trimIndent(),
        userId,
    )

    private fun insertAddress(customerId: UUID): UUID = insertReturningId(
        """
        insert into customer_addresses (
            customer_id, label, village_id, landmark, telegram_location_lat, telegram_location_lng, location_source, is_default
        )
        values (?, 'Uy', '10000000-0000-0000-0000-000000000001', 'Ko''k darvoza', 40.9988000, 71.6726000, 'TELEGRAM_LOCATION', true)
        returning id
        """.trimIndent(),
        customerId,
    )

    private fun insertMenuItem(restaurantId: UUID, priceUzs: Int): UUID {
        val category = insertReturningId(
            "insert into menu_categories (restaurant_id, name) values (?, 'Test') returning id",
            restaurantId,
        )
        return insertReturningId(
            """
            insert into menu_items (restaurant_id, category_id, name, price_uzs, is_available)
            values (?, ?, 'Test item', ?, true)
            returning id
            """.trimIndent(),
            restaurantId,
            category,
            priceUzs,
        )
    }

    private fun insertOrder(
        customerId: UUID,
        restaurantId: UUID,
        addressId: UUID?,
        status: OrderStatus,
        assignedDriverId: UUID? = null,
    ): UUID = insertReturningId(
        """
        insert into orders (
            customer_id, restaurant_id, address_id, assigned_driver_id, status,
            subtotal_uzs, delivery_fee_uzs, total_uzs
        )
        values (?, ?, ?, ?, ?, 72000, 15000, 87000)
        returning id
        """.trimIndent(),
        customerId,
        restaurantId,
        addressId,
        assignedDriverId,
        status.name,
    )

    private fun insertPayment(orderId: UUID, amountUzs: Int) {
        execute(
            "insert into payments (order_id, method, status, amount_uzs) values (?, 'CASH', 'PENDING', ?)",
            orderId,
            amountUzs,
        )
    }

    private fun setRestaurantFullPhoneVisible(restaurantId: UUID, visible: Boolean) {
        execute("update restaurants set full_phone_visible_to_restaurant = ? where id = ?", visible, restaurantId)
    }

    private fun findOrder(orderId: UUID, recipient: OrderRecipient): Map<String, Any?> {
        val order = when (recipient) {
            OrderRecipient.ADMIN -> orderRepository.getAdmin(orderId)
            OrderRecipient.RESTAURANT -> orderRepository.getForRestaurantNotification(orderId)
            else -> DatabaseFactory.query {
                val method = OrderRepository::class.java.getDeclaredMethod(
                    "findOrderInConnection",
                    java.sql.Connection::class.java,
                    UUID::class.java,
                    OrderRecipient::class.java,
                )
                method.isAccessible = true
                method.invoke(orderRepository, this, orderId, recipient)
            } as uz.norineats.modules.orders.OrderDto
        }
        return mapOf(
            "customer_phone" to order.customerPhone,
            "delivery_latitude" to order.deliveryLatitude,
            "delivery_longitude" to order.deliveryLongitude,
        )
    }

    private fun insertReturningId(sql: String, vararg values: Any?): UUID = DatabaseFactory.tx {
        prepareStatement(sql).use { stmt ->
            values.forEachIndexed { index, value -> stmt.setObject(index + 1, value) }
            stmt.executeQuery().use { rs ->
                rs.next()
                rs.getObject("id", UUID::class.java)
            }
        }
    }

    private fun execute(sql: String, vararg values: Any?) {
        DatabaseFactory.tx {
            prepareStatement(sql).use { stmt ->
                values.forEachIndexed { index, value -> stmt.setObject(index + 1, value) }
                stmt.executeUpdate()
            }
        }
    }

    private inline fun <reified T> scalar(sql: String): T = DatabaseFactory.query {
        prepareStatement(sql).use { stmt ->
            stmt.executeQuery().use { rs ->
                rs.next()
                rs.getObject(1) as T
            }
        }
    }

    private fun queryOne(sql: String): Map<String, Any?> = DatabaseFactory.query {
        prepareStatement(sql).use { stmt ->
            stmt.executeQuery().use { rs ->
                rs.next()
                (1..rs.metaData.columnCount).associate { index ->
                    rs.metaData.getColumnName(index) to rs.getObject(index)
                }
            }
        }
    }
}
