package org.stuvvion.stuvcommerce.orders.application.service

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

    override suspend fun createPending(organizationId: UUID, ref: UUID, customerEmail: String, currency: String, lines: List<PricedLine>, customerId: UUID?, charges: OrderCharges): OrderSummary {
        val now = clock.instant()
        val total = lines.sumOf { Math.multiplyExact(it.unitCents, it.quantity.toLong()) } - charges.discountCents + charges.shippingCents
        val o = Order(
            UUID.randomUUID(), organizationId, ref, OrderStatus.PENDING, customerEmail, currency, total, null,
            lines.map { OrderLine(it.sku, it.name, it.quantity, it.unitCents, it.vatPercent) }, now, now, customerId, charges,
        )
        return tx.inTransaction { repo.insertIfAbsent(o) }.toSummary()
    }

    override suspend fun summary(organizationId: UUID, ref: UUID): OrderSummary? = repo.findByRef(organizationId, ref)?.toSummary()

    override suspend fun confirm(organizationId: UUID, ref: UUID) {
        tx.inTransaction {   // idempotente: si ya está CONFIRMED no hace nada
            if (repo.transition(organizationId, ref, "PENDING", "CONFIRMED", null, clock.instant())) {
                val order = repo.findByRef(organizationId, ref)!!
                notifications.order(organizationId, OrderEvent.CONFIRMED, order.toNotice())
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
