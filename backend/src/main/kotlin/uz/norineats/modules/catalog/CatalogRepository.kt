package uz.norineats.modules.catalog

import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.uuid
import uz.norineats.core.errors.notFound
import java.sql.ResultSet
import java.util.UUID

class CatalogRepository {
    fun listRestaurants(): List<RestaurantDto> = DatabaseFactory.query {
        prepareStatement(
            """
            select r.*, v.name as village_name
            from restaurants r
            left join villages v on v.id = r.village_id
            order by r.status = 'OPEN' desc, r.name
            """.trimIndent(),
        ).use { stmt ->
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.toRestaurantDto())
                }
            }
        }
    }

    fun getRestaurant(id: UUID): RestaurantDto = DatabaseFactory.query {
        prepareStatement(
            """
            select r.*, v.name as village_name
            from restaurants r
            left join villages v on v.id = r.village_id
            where r.id = ?
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, id)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) notFound("Restaurant not found.")
                rs.toRestaurantDto()
            }
        }
    }

    fun menu(restaurantId: UUID): MenuDto {
        val restaurant = getRestaurant(restaurantId)
        val categories = DatabaseFactory.query {
            val categoryRows = linkedMapOf<String, Pair<String, MutableList<MenuItemDto>>>()
            prepareStatement(
                """
                select
                    c.id as category_id,
                    c.name as category_name,
                    i.id as item_id,
                    i.restaurant_id,
                    i.name as item_name,
                    i.description,
                    i.price_uzs,
                    i.image_url,
                    i.is_available,
                    i.is_popular
                from menu_categories c
                left join menu_items i on i.category_id = c.id
                where c.restaurant_id = ?
                order by c.sort_order, c.name, i.sort_order, i.name
                """.trimIndent(),
            ).use { stmt ->
                stmt.setObject(1, restaurantId)
                stmt.executeQuery().use { rs ->
                    while (rs.next()) {
                        val categoryId = rs.uuid("category_id").toString()
                        val pair = categoryRows.getOrPut(categoryId) {
                            rs.getString("category_name") to mutableListOf()
                        }
                        if (rs.getObject("item_id") != null) {
                            pair.second.add(
                                MenuItemDto(
                                    id = rs.uuid("item_id").toString(),
                                    restaurantId = rs.uuid("restaurant_id").toString(),
                                    categoryId = categoryId,
                                    name = rs.getString("item_name"),
                                    description = rs.getString("description"),
                                    priceUzs = rs.getInt("price_uzs"),
                                    imageUrl = rs.getString("image_url"),
                                    isAvailable = rs.getBoolean("is_available"),
                                    isPopular = rs.getBoolean("is_popular"),
                                ),
                            )
                        }
                    }
                }
            }
            categoryRows.map { (id, pair) -> MenuCategoryDto(id, pair.first, pair.second) }
        }
        return MenuDto(restaurant, categories)
    }

    fun menuItemsByIds(ids: List<UUID>): Map<UUID, MenuItemDto> {
        if (ids.isEmpty()) return emptyMap()
        return DatabaseFactory.query {
            val placeholders = ids.joinToString(",") { "?" }
            prepareStatement(
                """
                select id, restaurant_id, category_id, name, description, price_uzs, image_url, is_available, is_popular
                from menu_items
                where id in ($placeholders)
                """.trimIndent(),
            ).use { stmt ->
                ids.forEachIndexed { index, id -> stmt.setObject(index + 1, id) }
                stmt.executeQuery().use { rs ->
                    buildMap {
                        while (rs.next()) {
                            val item = MenuItemDto(
                                id = rs.uuid("id").toString(),
                                restaurantId = rs.uuid("restaurant_id").toString(),
                                categoryId = rs.getObject("category_id")?.toString(),
                                name = rs.getString("name"),
                                description = rs.getString("description"),
                                priceUzs = rs.getInt("price_uzs"),
                                imageUrl = rs.getString("image_url"),
                                isAvailable = rs.getBoolean("is_available"),
                                isPopular = rs.getBoolean("is_popular"),
                            )
                            put(UUID.fromString(item.id), item)
                        }
                    }
                }
            }
        }
    }

    private fun ResultSet.toRestaurantDto(): RestaurantDto =
        RestaurantDto(
            id = uuid("id").toString(),
            name = getString("name"),
            slug = getString("slug"),
            villageName = getString("village_name"),
            address = getString("address"),
            phone = getString("phone"),
            status = getString("status"),
            defaultPrepMinutes = getInt("default_prep_minutes"),
            deliveryFeeUzs = getInt("delivery_fee_uzs"),
            minOrderUzs = getInt("min_order_uzs"),
            imageUrl = getString("image_url"),
        )
}

