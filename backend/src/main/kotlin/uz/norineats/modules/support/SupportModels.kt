package uz.norineats.modules.support

import kotlinx.serialization.Serializable

@Serializable
data class CreateSupportTicketRequest(
    val orderId: String? = null,
    val reason: String,
    val message: String? = null,
)

@Serializable
data class CreateSupportMessageRequest(
    val messageType: String = "TEXT",
    val text: String? = null,
    val photoUrl: String? = null,
    val voiceFileId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

@Serializable
data class SupportTicketDto(
    val id: String,
    val orderId: String? = null,
    val status: String,
    val reason: String,
    val createdAt: String,
    val messages: List<SupportMessageDto> = emptyList(),
)

@Serializable
data class SupportMessageDto(
    val id: String,
    val senderUserId: String? = null,
    val senderAdminId: String? = null,
    val messageType: String,
    val text: String? = null,
    val photoUrl: String? = null,
    val voiceFileId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val createdAt: String,
)
