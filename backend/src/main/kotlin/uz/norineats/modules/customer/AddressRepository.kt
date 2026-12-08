package uz.norineats.modules.customer

import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.uuid
import uz.norineats.core.errors.notFound
import java.sql.ResultSet
import java.util.UUID

class AddressRepository {
    fun list(customerId: UUID): List<AddressDto> = DatabaseFactory.query {
        prepareStatement(
            """
            select a.*, v.name as village_name
            from customer_addresses a
            left join villages v on v.id = a.village_id
            where a.customer_id = ?
            order by a.is_default desc, a.created_at desc
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, customerId)
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.toAddressDto())
                }
            }
        }
    }

    fun create(customerId: UUID, request: CreateAddressRequest): AddressDto = DatabaseFactory.tx {
        if (request.isDefault) clearDefault(customerId)

        prepareStatement(
            """
            insert into customer_addresses (
                customer_id, label, village_id, mahalla, street, landmark, house_description, phone,
                telegram_location_lat, telegram_location_lng, manual_lat, manual_lng, location_source, is_default
            )
            values (?, ?, ?::uuid, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            returning *
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, customerId)
            stmt.setString(2, request.label.ifBlank { "Uy" })
            stmt.setString(3, request.villageId)
            stmt.setString(4, request.mahalla)
            stmt.setString(5, request.street)
            stmt.setString(6, request.landmark)
            stmt.setString(7, request.houseDescription)
            stmt.setString(8, request.phone)
            val source = request.locationSource
            if (source == "TELEGRAM_LOCATION") {
                stmt.setObject(9, request.latitude)
                stmt.setObject(10, request.longitude)
                stmt.setObject(11, null)
                stmt.setObject(12, null)
            } else {
                stmt.setObject(9, null)
                stmt.setObject(10, null)
                stmt.setObject(11, request.latitude)
                stmt.setObject(12, request.longitude)
            }
            stmt.setString(13, source)
            stmt.setBoolean(14, request.isDefault)
            stmt.executeQuery().use { rs ->
                rs.next()
                val id = rs.uuid("id")
                findInConnection(id)
            }
        }
    }

    fun update(customerId: UUID, addressId: UUID, request: UpdateAddressRequest): AddressDto = DatabaseFactory.tx {
        if (request.isDefault == true) clearDefault(customerId)

        prepareStatement(
            """
            update customer_addresses set
                label = coalesce(?, label),
                village_id = coalesce(?::uuid, village_id),
                mahalla = coalesce(?, mahalla),
                street = coalesce(?, street),
                landmark = coalesce(?, landmark),
                house_description = coalesce(?, house_description),
                phone = coalesce(?, phone),
                manual_lat = coalesce(?, manual_lat),
                manual_lng = coalesce(?, manual_lng),
                location_source = coalesce(?, location_source),
                is_default = coalesce(?, is_default)
            where id = ? and customer_id = ?
            returning id
            """.trimIndent(),
        ).use { stmt ->
            stmt.setString(1, request.label)
            stmt.setString(2, request.villageId)
            stmt.setString(3, request.mahalla)
            stmt.setString(4, request.street)
            stmt.setString(5, request.landmark)
            stmt.setString(6, request.houseDescription)
            stmt.setString(7, request.phone)
            stmt.setObject(8, request.latitude)
            stmt.setObject(9, request.longitude)
            stmt.setString(10, request.locationSource)
            stmt.setObject(11, request.isDefault)
            stmt.setObject(12, addressId)
            stmt.setObject(13, customerId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) notFound("Address not found.")
                findInConnection(addressId)
            }
        }
    }

    fun defaultAddress(customerId: UUID): AddressDto? = DatabaseFactory.query {
        prepareStatement(
            """
            select a.*, v.name as village_name
            from customer_addresses a
            left join villages v on v.id = a.village_id
            where a.customer_id = ? and a.is_default = true
            order by a.created_at desc
            limit 1
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, customerId)
            stmt.executeQuery().use { rs -> if (rs.next()) rs.toAddressDto() else null }
        }
    }

    private fun java.sql.Connection.clearDefault(customerId: UUID) {
        prepareStatement("update customer_addresses set is_default = false where customer_id = ?").use { stmt ->
            stmt.setObject(1, customerId)
            stmt.executeUpdate()
        }
    }

    private fun java.sql.Connection.findInConnection(addressId: UUID): AddressDto {
        prepareStatement(
            """
            select a.*, v.name as village_name
            from customer_addresses a
            left join villages v on v.id = a.village_id
            where a.id = ?
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, addressId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) notFound("Address not found.")
                return rs.toAddressDto()
            }
        }
    }

    private fun ResultSet.toAddressDto(): AddressDto {
        val source = getString("location_source")
        val lat = if (source == "TELEGRAM_LOCATION") getBigDecimal("telegram_location_lat") else getBigDecimal("manual_lat")
        val lng = if (source == "TELEGRAM_LOCATION") getBigDecimal("telegram_location_lng") else getBigDecimal("manual_lng")
        return AddressDto(
            id = uuid("id").toString(),
            label = getString("label"),
            villageId = getObject("village_id")?.toString(),
            villageName = getString("village_name"),
            mahalla = getString("mahalla"),
            street = getString("street"),
            landmark = getString("landmark"),
            houseDescription = getString("house_description"),
            phone = getString("phone"),
            latitude = lat?.toDouble(),
            longitude = lng?.toDouble(),
            locationSource = source,
            isDefault = getBoolean("is_default"),
        )
    }
}

