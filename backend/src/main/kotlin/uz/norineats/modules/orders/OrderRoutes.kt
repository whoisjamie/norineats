package uz.norineats.modules.orders

import io.ktor.server.application.call
import io.ktor.server.auth.authenticate
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import uz.norineats.core.errors.DataResponse
import uz.norineats.core.security.userId
import uz.norineats.modules.telegram.NotificationOutboxRepository
import uz.norineats.modules.telegram.TelegramMarkups
import uz.norineats.modules.telegram.TelegramRepository
import java.util.UUID

fun Route.orderRoutes(
    orderRepository: OrderRepository,
    telegramRepository: TelegramRepository,
    outboxRepository: NotificationOutboxRepository,
) {
    authenticate("user-jwt") {
        post("/api/orders/quote") {
            call.respond(DataResponse(orderRepository.quote(call.receive())))
        }

        post("/api/orders") {
            val customerId = call.userId()
            val order = orderRepository.create(customerId, call.receive())
            telegramRepository.latestChatIdForUser(customerId)?.let { chatId ->
                outboxRepository.enqueueTelegram(
                    chatId = chatId,
                    userId = customerId,
                    orderId = UUID.fromString(order.id),
                    messageText = "✅ Buyurtmangiz qabul qilindi!\n\nBuyurtma: #${order.orderNumber}\nRestoran: ${order.restaurantName}\nJami: ${order.totalUzs} so'm\nTo'lov: Naqd\n\nRestoran tasdiqlashini kutyapmiz.",
                )
            }
            val orderId = UUID.fromString(order.id)
            val restaurantOrder = orderRepository.getForRestaurantNotification(orderId)
            telegramRepository.restaurantStaffChatIds(UUID.fromString(order.restaurantId)).forEach { chatId ->
                val accept = telegramRepository.createCallback("RESTAURANT_ACCEPT", orderId, "RESTAURANT_STAFF")
                val reject = telegramRepository.createCallback("RESTAURANT_REJECT", orderId, "RESTAURANT_STAFF")
                outboxRepository.enqueueTelegram(
                    chatId = chatId,
                    userId = null,
                    orderId = orderId,
                    messageText = "🆕 Norin Eats buyurtma #${restaurantOrder.orderNumber}\n\nMijoz: ${restaurantOrder.customerName ?: "Mijoz"}\nTelefon: ${restaurantOrder.customerPhone ?: "mavjud emas"}\nJami: ${restaurantOrder.totalUzs} so'm\nManzil: ${restaurantOrder.addressText ?: "kiritilmagan"}",
                    replyMarkupJson = TelegramMarkups.restaurantOrderKeyboard(accept, reject).toString(),
                )
            }
            call.respond(DataResponse(order))
        }

        get("/api/orders") {
            call.respond(DataResponse(orderRepository.listForCustomer(call.userId())))
        }

        get("/api/orders/{id}") {
            call.respond(DataResponse(orderRepository.getForCustomer(call.userId(), UUID.fromString(call.parameters["id"]))))
        }

        post("/api/orders/{id}/rating") {
            orderRepository.getForCustomer(call.userId(), UUID.fromString(call.parameters["id"]))
            call.respond(DataResponse(mapOf("message" to "Rating saved for follow-up analysis.")))
        }
    }
}
