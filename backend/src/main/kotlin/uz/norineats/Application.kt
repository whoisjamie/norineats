package uz.norineats

import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationStopping
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.callid.CallId
import io.ktor.server.plugins.callid.callId
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.cors.routing.CORS
import io.ktor.server.request.httpMethod
import io.ktor.server.request.path
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import org.slf4j.event.Level
import uz.norineats.core.config.AppConfig
import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.errors.DataResponse
import uz.norineats.core.errors.configureStatusPages
import uz.norineats.core.security.JwtService
import uz.norineats.core.security.TelegramInitDataValidator
import uz.norineats.core.security.configureJwtAuth
import uz.norineats.modules.admin.AdminRepository
import uz.norineats.modules.admin.AdminOpsRepository
import uz.norineats.modules.admin.adminRoutes
import uz.norineats.modules.auth.authRoutes
import uz.norineats.modules.catalog.CatalogRepository
import uz.norineats.modules.catalog.catalogRoutes
import uz.norineats.modules.customer.AddressRepository
import uz.norineats.modules.customer.UserRepository
import uz.norineats.modules.customer.customerRoutes
import uz.norineats.modules.orders.DriverRepository
import uz.norineats.modules.orders.OrderActionAuthorizationService
import uz.norineats.modules.orders.OrderRepository
import uz.norineats.modules.orders.orderRoutes
import uz.norineats.modules.support.SupportRepository
import uz.norineats.modules.support.supportRoutes
import uz.norineats.modules.telegram.NotificationOutboxRepository
import uz.norineats.modules.telegram.NotificationWorker
import uz.norineats.modules.telegram.TelegramBotService
import uz.norineats.modules.telegram.TelegramClient
import uz.norineats.modules.telegram.TelegramRepository
import uz.norineats.modules.telegram.telegramRoutes
import java.util.UUID

fun main() {
    val config = AppConfig.load()
    embeddedServer(Netty, port = config.port, module = { module(config) }).start(wait = true)
}

fun Application.module(config: AppConfig = AppConfig.load()) {
    val logger = LoggerFactory.getLogger("NorinEatsApplication")
    install(ContentNegotiation) {
        json(Json {
            ignoreUnknownKeys = true
            prettyPrint = config.isLocal
            encodeDefaults = true
        })
    }
    install(CallId) {
        header(HttpHeaders.XRequestId)
        generate { UUID.randomUUID().toString() }
        verify { it.isNotBlank() && it.length <= 128 }
    }
    install(CallLogging) {
        level = Level.INFO
        mdc("request_id") { call -> call.callId ?: "none" }
        filter { call -> call.request.path() != "/health" }
        format { call ->
            "${call.request.httpMethod.value} ${call.request.path()}"
        }
    }
    install(CORS) {
        anyHost()
        allowHeader(HttpHeaders.Authorization)
        allowHeader(HttpHeaders.ContentType)
        allowMethod(HttpMethod.Get)
        allowMethod(HttpMethod.Post)
        allowMethod(HttpMethod.Patch)
        allowMethod(HttpMethod.Delete)
    }
    configureStatusPages()

    logger.info("Starting Norin Eats backend env={} port={} miniAppUrl={}", config.appEnv, config.port, config.miniAppUrl)
    DatabaseFactory.init(config)

    val jwtService = JwtService(config)
    configureJwtAuth(jwtService.verifier)

    val userRepository = UserRepository()
    val addressRepository = AddressRepository()
    val adminRepository = AdminRepository()
    val adminOpsRepository = AdminOpsRepository()
    val catalogRepository = CatalogRepository()
    val authorizationService = OrderActionAuthorizationService()
    val orderRepository = OrderRepository(catalogRepository, authorizationService)
    val driverRepository = DriverRepository()
    val supportRepository = SupportRepository()
    val telegramRepository = TelegramRepository()
    val outboxRepository = NotificationOutboxRepository()
    val telegramClient = TelegramClient(config.telegramBotToken)
    val telegramInitDataValidator = TelegramInitDataValidator(config.telegramBotToken)
    val botService = TelegramBotService(
        config = config,
        telegramClient = telegramClient,
        telegramRepository = telegramRepository,
        userRepository = userRepository,
        addressRepository = addressRepository,
        orderRepository = orderRepository,
        driverRepository = driverRepository,
    )
    val notificationWorker = NotificationWorker(outboxRepository, telegramClient)

    adminRepository.seedInitialAdmin(config)
    notificationWorker.start()
    environment.monitor.subscribe(ApplicationStopping) {
        logger.info("Stopping Norin Eats backend")
        notificationWorker.stop()
        DatabaseFactory.close()
    }

    routing {
        get("/health") {
            call.respond(DataResponse(mapOf("status" to "ok", "service" to "norineats-backend")))
        }

        authRoutes(config, jwtService, telegramInitDataValidator, userRepository, adminRepository)
        customerRoutes(userRepository, addressRepository)
        catalogRoutes(catalogRepository)
        orderRoutes(orderRepository, telegramRepository, outboxRepository)
        supportRoutes(supportRepository, authorizationService)
        adminRoutes(orderRepository, catalogRepository, supportRepository, outboxRepository, adminOpsRepository)
        telegramRoutes(config, botService)
    }
}
