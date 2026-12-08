package uz.norineats.modules.catalog

import kotlinx.serialization.Serializable

@Serializable
data class RestaurantDto(
    val id: String,
    val name: String,
    val slug: String,
    val villageName: String? = null,
    val address: String,
    val phone: String? = null,
    val status: String,
    val defaultPrepMinutes: Int,
    val deliveryFeeUzs: Int,
    val minOrderUzs: Int,
    val imageUrl: String? = null,
)

@Serializable
data class MenuDto(
    val restaurant: RestaurantDto,
    val categories: List<MenuCategoryDto>,
)

@Serializable
data class MenuCategoryDto(
    val id: String,
    val name: String,
    val items: List<MenuItemDto>,
)

@Serializable
data class MenuItemDto(
    val id: String,
    val restaurantId: String,
    val categoryId: String? = null,
    val name: String,
    val description: String? = null,
    val priceUzs: Int,
    val imageUrl: String? = null,
    val isAvailable: Boolean,
    val isPopular: Boolean,
)

