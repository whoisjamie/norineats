package uz.norineats.modules.admin

import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import uz.norineats.core.errors.DataResponse
import uz.norineats.core.errors.validationError
import uz.norineats.core.security.adminId
import uz.norineats.modules.catalog.CatalogRepository
import uz.norineats.modules.orders.AssignDriverRequest
import uz.norineats.modules.orders.OrderRepository
import uz.norineats.modules.orders.OrderStatus
import uz.norineats.modules.orders.UpdateOrderStatusRequest
import uz.norineats.modules.support.SupportRepository
import uz.norineats.modules.telegram.NotificationOutboxRepository
import java.time.LocalDate
import java.util.UUID

fun Route.adminRoutes(
    orderRepository: OrderRepository,
    catalogRepository: CatalogRepository,
    supportRepository: SupportRepository,
    outboxRepository: NotificationOutboxRepository,
    adminOpsRepository: AdminOpsRepository,
) {
    authenticate("admin-jwt") {
        route("/api/admin") {
            get("/orders") {
                call.respond(DataResponse(orderRepository.listAdmin(call.request.queryParameters["status"])))
            }

            get("/orders/{id}") {
                call.respond(DataResponse(orderRepository.getAdmin(UUID.fromString(call.parameters["id"]))))
            }

            patch("/orders/{id}/status") {
                val request = call.receive<UpdateOrderStatusRequest>()
                val newStatus = runCatching { OrderStatus.valueOf(request.status) }
                    .getOrElse { validationError("Invalid order status.") }
                val orderId = UUID.fromString(call.parameters["id"])
                val adminId = call.adminId()
                val order = orderRepository.updateStatus(
                    orderId = orderId,
                    newStatus = newStatus,
                    actorUserId = null,
                    source = "ADMIN_PANEL",
                    note = request.note,
                )
                adminOpsRepository.recordOrderAdminAction(
                    orderId = orderId,
                    adminId = adminId,
                    noteType = "STATUS_CHANGE",
                    note = buildString {
                        append("Status changed to ${newStatus.name}.")
                        request.note?.takeIf { it.isNotBlank() }?.let { append(" Note: $it") }
                    },
                )
                call.respond(
                    DataResponse(order),
                )
            }

            post("/orders/{id}/assign-driver") {
                val request = call.receive<AssignDriverRequest>()
                val orderId = UUID.fromString(call.parameters["id"])
                val adminId = call.adminId()
                val order = orderRepository.assignDriver(
                    orderId = orderId,
                    driverId = UUID.fromString(request.driverId),
                    adminId = adminId,
                )
                adminOpsRepository.recordOrderAdminAction(
                    orderId = orderId,
                    adminId = adminId,
                    noteType = "DRIVER_ASSIGNMENT",
                    note = "Driver assigned: ${request.driverId}.",
                )
                call.respond(DataResponse(order))
            }

            get("/orders/{id}/cash-ledger") {
                call.respond(DataResponse(adminOpsRepository.orderCashLedger(UUID.fromString(call.parameters["id"]))))
            }

            get("/orders/{id}/notes") {
                call.respond(DataResponse(adminOpsRepository.orderNotes(UUID.fromString(call.parameters["id"]))))
            }

            post("/orders/{id}/notes") {
                call.respond(
                    DataResponse(
                        adminOpsRepository.addOrderNote(
                            orderId = UUID.fromString(call.parameters["id"]),
                            adminId = call.adminId(),
                            request = call.receive(),
                        ),
                    ),
                )
            }

            get("/drivers") {
                call.respond(DataResponse(orderRepository.listDrivers()))
            }

            get("/drivers/cash-summary") {
                call.respond(DataResponse(adminOpsRepository.driverCashSummaries()))
            }

            get("/restaurants") {
                call.respond(DataResponse(catalogRepository.listRestaurants()))
            }

            get("/restaurants/{id}/menu") {
                call.respond(DataResponse(catalogRepository.menu(UUID.fromString(call.parameters["id"]))))
            }

            get("/users") {
                call.respond(DataResponse(adminOpsRepository.users()))
            }

            get("/villages") {
                call.respond(DataResponse(adminOpsRepository.villages()))
            }

            get("/delivery-zones") {
                call.respond(DataResponse(adminOpsRepository.deliveryZones()))
            }

            get("/cash-ledger") {
                call.respond(DataResponse(adminOpsRepository.cashLedger()))
            }

            get("/reports/daily") {
                val date = call.request.queryParameters["date"]
                    ?.let { runCatching { LocalDate.parse(it) }.getOrElse { validationError("Invalid report date.") } }
                    ?: LocalDate.now()
                call.respond(DataResponse(adminOpsRepository.dailyReport(date)))
            }

            get("/support/tickets") {
                call.respond(DataResponse(supportRepository.listAdmin(call.request.queryParameters["status"])))
            }

            post("/support/tickets/{id}/messages") {
                call.respond(
                    DataResponse(
                        supportRepository.addAdminMessage(
                            ticketId = UUID.fromString(call.parameters["id"]),
                            senderAdminId = call.adminId(),
                            request = call.receive(),
                        ),
                    ),
                )
            }

            get("/telegram/logs") {
                call.respond(DataResponse(adminOpsRepository.telegramMessages()))
            }

            post("/notifications/flush") {
                call.respond(DataResponse(mapOf("message" to "Outbox worker flushes pending Telegram notifications automatically.")))
            }
        }
    }
}
