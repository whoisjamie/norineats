package uz.norineats.modules.orders

import kotlinx.serialization.Serializable

enum class OrderStatus {
    AWAITING_RESTAURANT,
    RESTAURANT_ACCEPTED,
    PREPARING,
    READY_FOR_PICKUP,
    DRIVER_ASSIGNED,
    DRIVER_ACCEPTED,
    TO_RESTAURANT,
    PICKED_UP,
    ON_THE_WAY,
    NEARBY,
    DELIVERED,
    RESTAURANT_REJECTED,
    CANCELLED,
    PROBLEM,
}

object OrderStateMachine {
    private val allowed = mapOf(
        OrderStatus.AWAITING_RESTAURANT to setOf(
            OrderStatus.RESTAURANT_ACCEPTED,
            OrderStatus.PREPARING,
            OrderStatus.RESTAURANT_REJECTED,
            OrderStatus.CANCELLED,
            OrderStatus.PROBLEM,
        ),
        OrderStatus.RESTAURANT_ACCEPTED to setOf(OrderStatus.PREPARING, OrderStatus.READY_FOR_PICKUP, OrderStatus.PROBLEM, OrderStatus.CANCELLED),
        OrderStatus.PREPARING to setOf(OrderStatus.READY_FOR_PICKUP, OrderStatus.PROBLEM, OrderStatus.CANCELLED),
        OrderStatus.READY_FOR_PICKUP to setOf(OrderStatus.DRIVER_ASSIGNED, OrderStatus.PICKED_UP, OrderStatus.PROBLEM, OrderStatus.CANCELLED),
        OrderStatus.DRIVER_ASSIGNED to setOf(OrderStatus.DRIVER_ACCEPTED, OrderStatus.PROBLEM, OrderStatus.CANCELLED),
        OrderStatus.DRIVER_ACCEPTED to setOf(OrderStatus.TO_RESTAURANT, OrderStatus.PICKED_UP, OrderStatus.PROBLEM, OrderStatus.CANCELLED),
        OrderStatus.TO_RESTAURANT to setOf(OrderStatus.PICKED_UP, OrderStatus.PROBLEM, OrderStatus.CANCELLED),
        OrderStatus.PICKED_UP to setOf(OrderStatus.ON_THE_WAY, OrderStatus.PROBLEM),
        OrderStatus.ON_THE_WAY to setOf(OrderStatus.NEARBY, OrderStatus.DELIVERED, OrderStatus.PROBLEM),
        OrderStatus.NEARBY to setOf(OrderStatus.DELIVERED, OrderStatus.PROBLEM),
        OrderStatus.PROBLEM to setOf(OrderStatus.DRIVER_ASSIGNED, OrderStatus.ON_THE_WAY, OrderStatus.DELIVERED, OrderStatus.CANCELLED),
    )

    fun canMove(from: OrderStatus, to: OrderStatus): Boolean =
        from == to || allowed[from]?.contains(to) == true
}

@Serializable
data class CartItemRequest(
    val menuItemId: String,
    val quantity: Int,
    val note: String? = null,
)

@Serializable
data class OrderQuoteRequest(
    val restaurantId: String,
    val addressId: String? = null,
    val deliveryMode: String = "EXPRESS",
    val items: List<CartItemRequest>,
)

@Serializable
data class QuoteLineDto(
    val menuItemId: String,
    val name: String,
    val quantity: Int,
    val unitPriceUzs: Int,
    val lineTotalUzs: Int,
)

@Serializable
data class OrderQuoteDto(
    val restaurantId: String,
    val subtotalUzs: Int,
    val deliveryFeeUzs: Int,
    val totalUzs: Int,
    val minOrderUzs: Int,
    val warnings: List<String>,
    val lines: List<QuoteLineDto>,
)

@Serializable
data class OrderCreateRequest(
    val restaurantId: String,
    val addressId: String? = null,
    val deliveryMode: String = "EXPRESS",
    val paymentMethod: String = "CASH",
    val customerNote: String? = null,
    val items: List<CartItemRequest>,
)

@Serializable
data class OrderItemDto(
    val id: String,
    val menuItemId: String? = null,
    val name: String,
    val unitPriceUzs: Int,
    val quantity: Int,
    val lineTotalUzs: Int,
    val note: String? = null,
)

@Serializable
data class OrderStatusEventDto(
    val status: String,
    val source: String,
    val note: String? = null,
    val createdAt: String,
)

@Serializable
data class OrderDto(
    val id: String,
    val orderNumber: Long,
    val customerId: String,
    val customerName: String? = null,
    val customerPhone: String? = null,
    val restaurantId: String,
    val restaurantName: String,
    val addressId: String? = null,
    val addressLabel: String? = null,
    val addressText: String? = null,
    val assignedDriverId: String? = null,
    val assignedDriverName: String? = null,
    val status: String,
    val deliveryMode: String,
    val paymentMethod: String,
    val subtotalUzs: Int,
    val deliveryFeeUzs: Int,
    val totalUzs: Int,
    val customerNote: String? = null,
    val createdAt: String,
    val deliveredAt: String? = null,
    val deliveryLatitude: Double? = null,
    val deliveryLongitude: Double? = null,
    val items: List<OrderItemDto> = emptyList(),
    val timeline: List<OrderStatusEventDto> = emptyList(),
)

@Serializable
data class UpdateOrderStatusRequest(
    val status: String,
    val note: String? = null,
)

@Serializable
data class AssignDriverRequest(val driverId: String)

@Serializable
data class DriverDto(
    val id: String,
    val userId: String,
    val displayName: String,
    val phone: String? = null,
    val status: String,
    val cashBalanceUzs: Int,
)
