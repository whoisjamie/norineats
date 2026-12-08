package uz.norineats.modules.support

import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import uz.norineats.core.errors.DataResponse
import uz.norineats.core.security.userId
import uz.norineats.modules.orders.OrderActionAuthorizationService
import java.util.UUID

fun Route.supportRoutes(
    supportRepository: SupportRepository,
    authorizationService: OrderActionAuthorizationService,
) {
    authenticate("user-jwt") {
        post("/api/support/tickets") {
            val request = call.receive<CreateSupportTicketRequest>()
            request.orderId?.let { authorizationService.requireCustomerOwnsOrder(call.userId(), UUID.fromString(it)) }
            call.respond(DataResponse(supportRepository.createTicket(call.userId(), request)))
        }

        post("/api/support/tickets/{id}/messages") {
            val ticketId = UUID.fromString(call.parameters["id"])
            authorizationService.requireSupportTicketAccess(call.userId(), ticketId)
            call.respond(DataResponse(supportRepository.addMessage(ticketId, call.userId(), call.receive())))
        }
    }
}
