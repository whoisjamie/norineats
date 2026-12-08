package uz.norineats.modules.admin

import uz.norineats.core.database.DatabaseFactory
import uz.norineats.core.database.longOrNull
import uz.norineats.core.database.uuid
import uz.norineats.core.errors.validationError
import java.sql.ResultSet
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

class AdminOpsRepository {
    fun users(): List<AdminUserDto> = DatabaseFactory.query {
        prepareStatement("select * from users order by created_at desc limit 200").use { stmt ->
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        val name = listOfNotNull(rs.getString("telegram_first_name"), rs.getString("telegram_last_name"))
                            .joinToString(" ")
                            .ifBlank { null }
                        add(
                            AdminUserDto(
                                id = rs.uuid("id").toString(),
                                telegramId = rs.longOrNull("telegram_id"),
                                username = rs.getString("telegram_username"),
                                name = name,
                                phone = rs.getString("phone"),
                                role = rs.getString("role"),
                                language = rs.getString("language"),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun villages(): List<VillageDto> = DatabaseFactory.query {
        prepareStatement("select * from villages order by name").use { stmt ->
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(VillageDto(rs.uuid("id").toString(), rs.getString("name"), rs.getBoolean("is_active")))
                    }
                }
            }
        }
    }

    fun deliveryZones(): List<DeliveryZoneDto> = DatabaseFactory.query {
        prepareStatement(
            """
            select z.*, v.name as village_name
            from delivery_zones z
            join villages v on v.id = z.village_id
            order by v.name, z.name
            """.trimIndent(),
        ).use { stmt ->
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            DeliveryZoneDto(
                                id = rs.uuid("id").toString(),
                                villageId = rs.uuid("village_id").toString(),
                                villageName = rs.getString("village_name"),
                                name = rs.getString("name"),
                                baseFeeUzs = rs.getInt("base_fee_uzs"),
                                minOrderUzs = rs.getInt("min_order_uzs"),
                                isActive = rs.getBoolean("is_active"),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun cashLedger(): List<CashLedgerDto> = DatabaseFactory.query {
        prepareStatement(cashLedgerSql("order by cl.created_at desc limit 200")).use { stmt ->
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.toCashLedgerDto())
                }
            }
        }
    }

    fun orderCashLedger(orderId: UUID): List<CashLedgerDto> = DatabaseFactory.query {
        prepareStatement(cashLedgerSql("where cl.order_id = ? order by cl.created_at")).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.toCashLedgerDto())
                }
            }
        }
    }

    fun driverCashSummaries(): List<DriverCashSummaryDto> = DatabaseFactory.query {
        prepareStatement(
            """
            select
                d.id,
                d.display_name,
                d.status,
                d.cash_balance_uzs,
                (
                    select count(*)
                    from orders o
                    where o.assigned_driver_id = d.id
                      and o.status = 'DELIVERED'
                      and o.payment_method = 'CASH'
                ) as delivered_cash_orders,
                (
                    select coalesce(sum(o.total_uzs), 0)
                    from orders o
                    where o.assigned_driver_id = d.id
                      and o.status = 'DELIVERED'
                      and o.payment_method = 'CASH'
                ) as cash_expected_uzs,
                (
                    select coalesce(sum(cl.amount_uzs), 0)
                    from cash_ledger cl
                    where cl.driver_id = d.id
                      and cl.event_type = 'CUSTOMER_TO_DRIVER'
                ) as cash_collected_uzs,
                (
                    select coalesce(sum(cl.amount_uzs), 0)
                    from cash_ledger cl
                    where cl.driver_id = d.id
                      and cl.event_type = 'DRIVER_TO_RESTAURANT'
                ) as restaurant_payable_uzs,
                (
                    select coalesce(sum(cl.amount_uzs), 0)
                    from cash_ledger cl
                    where cl.driver_id = d.id
                      and cl.event_type = 'DRIVER_TO_ADMIN'
                ) as delivery_fees_uzs
            from drivers d
            order by d.status = 'ONLINE' desc, d.display_name
            """.trimIndent(),
        ).use { stmt ->
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            DriverCashSummaryDto(
                                driverId = rs.uuid("id").toString(),
                                displayName = rs.getString("display_name"),
                                status = rs.getString("status"),
                                deliveredCashOrders = rs.getInt("delivered_cash_orders"),
                                cashExpectedUzs = rs.getInt("cash_expected_uzs"),
                                cashCollectedUzs = rs.getInt("cash_collected_uzs"),
                                restaurantPayableUzs = rs.getInt("restaurant_payable_uzs"),
                                deliveryFeesUzs = rs.getInt("delivery_fees_uzs"),
                                cashBalanceUzs = rs.getInt("cash_balance_uzs"),
                            ),
                        )
                    }
                }
            }
        }
    }

    fun dailyReport(date: LocalDate): DailyOpsReportDto = DatabaseFactory.query {
        prepareStatement(
            """
            select
                count(*) as total_orders,
                count(*) filter (where status = 'DELIVERED') as delivered_orders,
                count(*) filter (where status = 'CANCELLED') as cancelled_orders,
                count(*) filter (where status = 'PROBLEM') as problem_orders,
                coalesce(sum(total_uzs), 0) as gross_sales_uzs,
                coalesce(sum(delivery_fee_uzs), 0) as delivery_fees_uzs,
                coalesce(sum(total_uzs) filter (
                    where payment_method = 'CASH'
                      and status not in ('CANCELLED', 'RESTAURANT_REJECTED')
                ), 0) as cash_expected_uzs,
                (
                    select coalesce(sum(cl.amount_uzs), 0)
                    from cash_ledger cl
                    join orders co on co.id = cl.order_id
                    where cl.event_type = 'CUSTOMER_TO_DRIVER'
                      and co.created_at >= ?::date
                      and co.created_at < (?::date + interval '1 day')
                ) as cash_collected_uzs
            from orders
            where created_at >= ?::date
              and created_at < (?::date + interval '1 day')
            """.trimIndent(),
        ).use { stmt ->
            val dateText = date.toString()
            stmt.setString(1, dateText)
            stmt.setString(2, dateText)
            stmt.setString(3, dateText)
            stmt.setString(4, dateText)
            stmt.executeQuery().use { rs ->
                rs.next()
                DailyOpsReportDto(
                    date = dateText,
                    totalOrders = rs.getInt("total_orders"),
                    deliveredOrders = rs.getInt("delivered_orders"),
                    cancelledOrders = rs.getInt("cancelled_orders"),
                    problemOrders = rs.getInt("problem_orders"),
                    grossSalesUzs = rs.getInt("gross_sales_uzs"),
                    deliveryFeesUzs = rs.getInt("delivery_fees_uzs"),
                    cashExpectedUzs = rs.getInt("cash_expected_uzs"),
                    cashCollectedUzs = rs.getInt("cash_collected_uzs"),
                )
            }
        }
    }

    fun orderNotes(orderId: UUID): List<AdminOrderNoteDto> = DatabaseFactory.query {
        prepareStatement(
            """
            select n.*, a.username as admin_username
            from admin_order_notes n
            left join admin_users a on a.id = n.admin_user_id
            where n.order_id = ?
            order by n.created_at desc
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(rs.toAdminOrderNoteDto())
                }
            }
        }
    }

    fun addOrderNote(orderId: UUID, adminId: UUID, request: CreateAdminOrderNoteRequest): AdminOrderNoteDto = DatabaseFactory.tx {
        val noteType = request.noteType.takeIf { it in setOf("CORRECTION", "STATUS_CHANGE", "DRIVER_ASSIGNMENT", "CASH_NOTE") } ?: "CORRECTION"
        val note = request.note.trim()
        if (note.isBlank()) validationError("Admin order note cannot be blank.")
        val created = insertOrderNote(orderId, adminId, noteType, note)
        insertAuditEvent(adminId, orderId, "ORDER_$noteType", """{"noteType":"$noteType"}""")
        created
    }

    fun recordOrderAdminAction(orderId: UUID, adminId: UUID, noteType: String, note: String) = DatabaseFactory.tx {
        insertOrderNote(orderId, adminId, noteType, note)
        insertAuditEvent(adminId, orderId, "ORDER_$noteType", """{"noteType":"$noteType"}""")
    }

    fun telegramMessages(): List<TelegramMessageLogDto> = DatabaseFactory.query {
        prepareStatement("select * from telegram_messages order by created_at desc limit 200").use { stmt ->
            stmt.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(
                            TelegramMessageLogDto(
                                id = rs.uuid("id").toString(),
                                chatId = rs.getLong("chat_id"),
                                telegramMessageId = rs.longOrNull("telegram_message_id"),
                                direction = rs.getString("direction"),
                                messageType = rs.getString("message_type"),
                                text = rs.getString("text"),
                                createdAt = rs.getObject("created_at", OffsetDateTime::class.java).toString(),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun cashLedgerSql(tail: String): String =
        """
        select
            cl.*,
            o.order_number,
            d.display_name as driver_name,
            r.name as restaurant_name
        from cash_ledger cl
        left join orders o on o.id = cl.order_id
        left join drivers d on d.id = cl.driver_id
        left join restaurants r on r.id = cl.restaurant_id
        $tail
        """.trimIndent()

    private fun java.sql.Connection.insertOrderNote(orderId: UUID, adminId: UUID, noteType: String, note: String): AdminOrderNoteDto {
        return prepareStatement(
            """
            insert into admin_order_notes (order_id, admin_user_id, note_type, note)
            values (?, ?, ?, ?)
            returning *
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, orderId)
            stmt.setObject(2, adminId)
            stmt.setString(3, noteType)
            stmt.setString(4, note)
            stmt.executeQuery().use { rs ->
                rs.next()
                rs.toAdminOrderNoteDto()
            }
        }
    }

    private fun java.sql.Connection.insertAuditEvent(adminId: UUID, orderId: UUID, action: String, metadata: String) {
        prepareStatement(
            """
            insert into audit_events (actor_admin_id, entity_type, entity_id, action, metadata)
            values (?, 'ORDER', ?, ?, ?::jsonb)
            """.trimIndent(),
        ).use { stmt ->
            stmt.setObject(1, adminId)
            stmt.setObject(2, orderId)
            stmt.setString(3, action)
            stmt.setString(4, metadata)
            stmt.executeUpdate()
        }
    }

    private fun ResultSet.toCashLedgerDto(): CashLedgerDto =
        CashLedgerDto(
            id = uuid("id").toString(),
            orderId = getObject("order_id")?.toString(),
            orderNumber = getLong("order_number").takeIf { !wasNull() },
            driverId = getObject("driver_id")?.toString(),
            driverName = getString("driver_name"),
            restaurantId = getObject("restaurant_id")?.toString(),
            restaurantName = getString("restaurant_name"),
            direction = getString("direction"),
            eventType = getString("event_type"),
            amountUzs = getInt("amount_uzs"),
            status = getString("status"),
            createdAt = getObject("created_at", OffsetDateTime::class.java).toString(),
        )

    private fun ResultSet.toAdminOrderNoteDto(): AdminOrderNoteDto =
        AdminOrderNoteDto(
            id = uuid("id").toString(),
            orderId = uuid("order_id").toString(),
            adminUserId = getObject("admin_user_id")?.toString(),
            adminUsername = runCatching { getString("admin_username") }.getOrNull(),
            noteType = getString("note_type"),
            note = getString("note"),
            createdAt = getObject("created_at", OffsetDateTime::class.java).toString(),
        )
}
