package uz.norineats.modules.admin

import kotlinx.serialization.Serializable

@Serializable
data class AdminUserDto(
    val id: String,
    val telegramId: Long? = null,
    val username: String? = null,
    val name: String? = null,
    val phone: String? = null,
    val role: String,
    val language: String,
)

@Serializable
data class VillageDto(val id: String, val name: String, val isActive: Boolean)

@Serializable
data class DeliveryZoneDto(
    val id: String,
    val villageId: String,
    val villageName: String,
    val name: String,
    val baseFeeUzs: Int,
    val minOrderUzs: Int,
    val isActive: Boolean,
)

@Serializable
data class CashLedgerDto(
    val id: String,
    val orderId: String? = null,
    val orderNumber: Long? = null,
    val driverId: String? = null,
    val driverName: String? = null,
    val restaurantId: String? = null,
    val restaurantName: String? = null,
    val direction: String,
    val eventType: String? = null,
    val amountUzs: Int,
    val status: String,
    val createdAt: String,
)

@Serializable
data class DriverCashSummaryDto(
    val driverId: String,
    val displayName: String,
    val status: String,
    val deliveredCashOrders: Int,
    val cashExpectedUzs: Int,
    val cashCollectedUzs: Int,
    val restaurantPayableUzs: Int,
    val deliveryFeesUzs: Int,
    val cashBalanceUzs: Int,
)

@Serializable
data class DailyOpsReportDto(
    val date: String,
    val totalOrders: Int,
    val deliveredOrders: Int,
    val cancelledOrders: Int,
    val problemOrders: Int,
    val grossSalesUzs: Int,
    val deliveryFeesUzs: Int,
    val cashExpectedUzs: Int,
    val cashCollectedUzs: Int,
)

@Serializable
data class AdminOrderNoteDto(
    val id: String,
    val orderId: String,
    val adminUserId: String? = null,
    val adminUsername: String? = null,
    val noteType: String,
    val note: String,
    val createdAt: String,
)

@Serializable
data class CreateAdminOrderNoteRequest(
    val noteType: String = "CORRECTION",
    val note: String,
)

@Serializable
data class TelegramMessageLogDto(
    val id: String,
    val chatId: Long,
    val telegramMessageId: Long? = null,
    val direction: String,
    val messageType: String,
    val text: String? = null,
    val createdAt: String,
)
