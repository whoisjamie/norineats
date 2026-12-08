package uz.norineats.modules.support

import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.uuid
import uz.norineats.core.errors.notFound
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.util.UUID

class SupportRepository {
    fun createTicket(customerId: UUID, request: CreateSupportTicketRequest): SupportTicketDto = DatabaseFactory.tx {
        val ticketId = prepareStatement(
            """
            insert into support_tickets (order_id, customer_id, reason)
            values (?::uuid, ?, ?)
            returning id
            """.trimIndent(),
        ).use { stmt ->
            stmt.setString(1, request.orderId)
            stmt.setObject(2, customerId)
            stmt.setString(3, request.reason)
            stmt.executeQuery().use { rs ->
                rs.next()
                rs.uuid("id")
            }
        }
        if (!request.message.isNullOrBlank()) {
            addMessageInConnection(ticketId, customerId, CreateSupportMessageRequest(text = request.message))
        }
        findInConnection(ticketId)
    }

    fun addMessage(ticketId: UUID, senderUserId: UUID, request: CreateSupportMessageRequest): SupportMessageDto = DatabaseFactory.tx {
        addMessageInConnection(ticketId, senderUserId, request)
    }

    fun addAdminMessage(ticketId: UUID, senderAdminId: UUID, request: CreateSupportMessageRequest): SupportMessageDto = DatabaseFactory.tx {
        prepareStatement("select 1 from support_tickets where id = ?").use { stmt ->
            stmt.setObject(1, ticketId)
            stmt.executeQuery().use { if (!it.next()) notFound("Support ticket not found.") }
        }
        prepareStatement(
            """
            insert into support_messages (
                ticket_id, sender_admin_id, message_type, text, photo_url, voice_file_id, location_lat, location_lng
            )
            values (?, ?, ?, ?, ?, ?, ?, ?)
            returning *
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, ticketId)
            stmt.setObject(2, senderAdminId)
            stmt.setString(3, request.messageType)
            stmt.setString(4, request.text)
            stmt.setString(5, request.photoUrl)
            stmt.setString(6, request.voiceFileId)
            stmt.setObject(7, request.latitude)
            stmt.setObject(8, request.longitude)
            stmt.executeQuery().use { rs ->
                rs.next()
                rs.toSupportMessageDto()
            }
        }
    }

    private fun java.sql.Connection.addMessageInConnection(
        ticketId: UUID,
        senderUserId: UUID,
        request: CreateSupportMessageRequest,
    ): SupportMessageDto {
        return prepareStatement(
            """
            insert into support_messages (
                ticket_id, sender_user_id, message_type, text, photo_url, voice_file_id, location_lat, location_lng
            )
            values (?, ?, ?, ?, ?, ?, ?, ?)
            returning *
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, ticketId)
            stmt.setObject(2, senderUserId)
            stmt.setString(3, request.messageType)
            stmt.setString(4, request.text)
            stmt.setString(5, request.photoUrl)
            stmt.setString(6, request.voiceFileId)
            stmt.setObject(7, request.latitude)
            stmt.setObject(8, request.longitude)
            stmt.executeQuery().use { rs ->
                rs.next()
                rs.toSupportMessageDto()
            }
        }
    }

    private fun java.sql.Connection.findInConnection(ticketId: UUID): SupportTicketDto {
        return prepareStatement("select * from support_tickets where id = ?").use { stmt ->
            stmt.setObject(1, ticketId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) notFound("Support ticket not found.")
                rs.toSupportTicketDto()
            }
        }
    }

    fun find(ticketId: UUID): SupportTicketDto = DatabaseFactory.query {
        prepareStatement("select * from support_tickets where id = ?").use { stmt ->
            stmt.setObject(1, ticketId)
            stmt.executeQuery().use { rs ->
                if (!rs.next()) notFound("Support ticket not found.")
                rs.toSupportTicketDto().copy(messages = messages(ticketId))
            }
        }
    }

    fun listAdmin(status: String? = null): List<SupportTicketDto> = DatabaseFactory.query {
        val sql = if (status.isNullOrBlank()) {
            "select * from support_tickets order by created_at desc limit 100"
        } else {
            "select * from support_tickets where status = ? order by created_at desc limit 100"
        }
        prepareStatement(sql).use { stmt ->
            if (!status.isNullOrBlank()) stmt.setString(1, status)
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.toSupportTicketDto())
                }
            }
        }
    }

    private fun messages(ticketId: UUID): List<SupportMessageDto> = DatabaseFactory.query {
        prepareStatement("select * from support_messages where ticket_id = ? order by created_at").use { stmt ->
            stmt.setObject(1, ticketId)
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.toSupportMessageDto())
                }
            }
        }
    }

    private fun ResultSet.toSupportTicketDto(): SupportTicketDto =
        SupportTicketDto(
            id = uuid("id").toString(),
            orderId = getObject("order_id")?.toString(),
            status = getString("status"),
            reason = getString("reason"),
            createdAt = getObject("created_at", OffsetDateTime::class.java).toString(),
        )

    private fun ResultSet.toSupportMessageDto(): SupportMessageDto =
        SupportMessageDto(
            id = uuid("id").toString(),
            senderUserId = getObject("sender_user_id")?.toString(),
            senderAdminId = getObject("sender_admin_id")?.toString(),
            messageType = getString("message_type"),
            text = getString("text"),
            photoUrl = getString("photo_url"),
            voiceFileId = getString("voice_file_id"),
            latitude = getBigDecimal("location_lat")?.toDouble(),
            longitude = getBigDecimal("location_lng")?.toDouble(),
            createdAt = getObject("created_at", OffsetDateTime::class.java).toString(),
        )
}
