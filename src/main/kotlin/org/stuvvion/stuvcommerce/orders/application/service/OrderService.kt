package org.stuvvion.stuvcommerce.orders.application.service

import org.stuvvion.stuvcommerce.orders.domain.model.SalesReport
import org.stuvvion.stuvcommerce.orders.domain.model.DaySales
import org.stuvvion.stuvcommerce.orders.domain.model.CurrencySales
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.Tender
import java.time.ZoneId
import java.time.LocalDate
import java.time.Clock
import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.invoicing.api.InvoicingApi
import org.stuvvion.stuvcommerce.notifications.api.NotificationsApi
import org.stuvvion.stuvcommerce.notifications.api.OrderEvent
import org.stuvvion.stuvcommerce.orders.api.OrderCharges
import org.stuvvion.stuvcommerce.orders.api.OrderSummary
import org.stuvvion.stuvcommerce.orders.api.OrdersApi
import org.stuvvion.stuvcommerce.orders.api.PricedLine
import org.stuvvion.stuvcommerce.orders.application.port.input.QueryOrders
import org.stuvvion.stuvcommerce.orders.application.port.output.OrderRepository
import org.stuvvion.stuvcommerce.orders.domain.model.Order
import org.stuvvion.stuvcommerce.orders.domain.model.OrderLine
import org.stuvvion.stuvcommerce.orders.domain.model.OrderStatus
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

class OrderService(private val repo: OrderRepository, private val notifications: NotificationsApi, private val invoicing: InvoicingApi, private val tx: TransactionRunner, private val clock: Clock) : OrdersApi, QueryOrders {

    override suspend fun salesReport(organizationId: UUID, days: Int, zone: String): SalesReport {
        if (days !in 1..366) throw InvalidInputException("days must be between 1 and 366")
        val id = runCatching { ZoneId.of(zone) }.getOrNull()?.takeIf { it.id in ZoneId.getAvailableZoneIds() } ?: throw InvalidInputException("unknown time zone")
        val today = LocalDate.now(clock.withZone(id))
        val from = today.minusDays(days - 1L)
        val since = from.atStartOfDay(id).toInstant()
        val currencies = repo.salesByDay(organizationId, since, id.id).groupBy { it.currency }.toSortedMap().map { (currency, rows) ->
            val sold = rows.filter { it.status == OrderStatus.CONFIRMED }
            val refunded = rows.filter { it.status == OrderStatus.REFUNDED }
            val byDay = sold.associateBy { it.date }
            CurrencySales(
                currency, sold.sumOf { it.orders }, sold.sumOf { it.totalCents }, refunded.sumOf { it.orders }, refunded.sumOf { it.totalCents },
                // Los días sin ventas también salen, en cero.
                (0 until days).map { from.plusDays(it.toLong()) }.map { DaySales(it, byDay[it]?.orders ?: 0, byDay[it]?.totalCents ?: 0) },
                repo.topProducts(organizationId, since, currency, 10),
            )
        }
        return SalesReport(from, today, id.id, currencies)
    }

    override suspend fun createPending(organizationId: UUID, ref: UUID, customerEmail: String, currency: String, lines: List<PricedLine>, customerId: UUID?, charges: OrderCharges, tender: Tender?): OrderSummary {
        val now = clock.instant()
        val total = lines.sumOf { Math.multiplyExact(it.unitCents, it.quantity.toLong()) } - charges.discountCents + charges.shippingCents
        val o = Order(
            UUID.randomUUID(), organizationId, ref, OrderStatus.PENDING, customerEmail, currency, total, null,
            lines.map { OrderLine(it.sku, it.name, it.quantity, it.unitCents, it.vatPercent) }, now, now, customerId, charges, tender,
        )
        return tx.inTransaction { repo.insertIfAbsent(o) }.toSummary()
    }

    override suspend fun summary(organizationId: UUID, ref: UUID): OrderSummary? = repo.findByRef(organizationId, ref)?.toSummary()

    override suspend fun confirm(organizationId: UUID, ref: UUID) {
        tx.inTransaction {   // idempotente: si ya está CONFIRMED no hace nada
            if (repo.transition(organizationId, ref, "PENDING", "CONFIRMED", null, clock.instant())) {
                val order = repo.findByRef(organizationId, ref)!!
                // En el mostrador el comprobante es la factura; no se avisa de un pedido por preparar.
                if (order.tender?.atCounter != true) notifications.order(organizationId, OrderEvent.CONFIRMED, order.toNotice())
                invoicing.orderPaid(organizationId, order.toInvoice())
            }
        }
    }

    override suspend fun cancel(organizationId: UUID, ref: UUID, reason: String) {
        repo.transition(organizationId, ref, "PENDING", "CANCELLED", reason.take(500), clock.instant())
    }

    override suspend fun countSince(organizationId: UUID, since: Instant): Long = repo.countSince(organizationId, since)

    override suspend fun get(organizationId: UUID, id: UUID): Order = repo.find(organizationId, id) ?: throw NotFoundException("order not found")
    override suspend fun list(organizationId: UUID, limit: Int, before: Instant?, email: String?): List<Order> =
        repo.list(organizationId, limit.coerceIn(1, 200), before, email?.trim()?.lowercase()?.ifEmpty { null })
    override suspend fun listForCustomer(organizationId: UUID, customerId: UUID, limit: Int, before: Instant?): List<Order> =
        repo.list(organizationId, limit.coerceIn(1, 100), before, customerId = customerId)

    private fun Order.toSummary() = OrderSummary(id, totalCents, currency, status.name)
}
