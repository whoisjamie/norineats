package uz.norineats.modules.admin

import kotlinx.serialization.Serializable

@Serializable
data class AdminStatsDto(
    val activeOrders: Int,
    val problemOrders: Int,
    val pendingNotifications: Int,
)

