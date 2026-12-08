package uz.norineats.modules.customer

import kotlinx.serialization.Serializable

@Serializable
data class UserDto(
    val id: String,
    val telegramId: Long? = null,
    val telegramUsername: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val phone: String? = null,
    val role: String,
    val language: String,
)

@Serializable
data class UpdateProfileRequest(
    val language: String? = null,
    val phone: String? = null,
)

@Serializable
data class AddressDto(
    val id: String,
    val label: String,
    val villageId: String? = null,
    val villageName: String? = null,
    val mahalla: String? = null,
    val street: String? = null,
    val landmark: String? = null,
    val houseDescription: String? = null,
    val phone: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationSource: String,
    val isDefault: Boolean,
)

@Serializable
data class CreateAddressRequest(
    val label: String = "Uy",
    val villageId: String? = null,
    val mahalla: String? = null,
    val street: String? = null,
    val landmark: String? = null,
    val houseDescription: String? = null,
    val phone: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationSource: String = "MANUAL",
    val isDefault: Boolean = false,
)

@Serializable
data class UpdateAddressRequest(
    val label: String? = null,
    val villageId: String? = null,
    val mahalla: String? = null,
    val street: String? = null,
    val landmark: String? = null,
    val houseDescription: String? = null,
    val phone: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationSource: String? = null,
    val isDefault: Boolean? = null,
)

