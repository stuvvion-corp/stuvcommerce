package org.stuvvion.stuvcommerce.orders.domain.model

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.orders.api.OrderCharges
import org.stuvvion.stuvcommerce.shared.domain.Tender

enum class OrderStatus { PENDING, CONFIRMED, CANCELLED, REFUNDED }

data class OrderLine(val sku: String, val name: String, val quantity: Int, val unitCents: Long, val vatPercent: Int? = null)

data class Order(
    val id: UUID, val organizationId: UUID, val ref: UUID, val status: OrderStatus, val customerEmail: String,
    val currency: String, val totalCents: Long, val cancelReason: String?, val lines: List<OrderLine>, val createdAt: Instant, val updatedAt: Instant,
    /** Solo si compró con la sesión iniciada. */
    val customerId: UUID? = null,
    val charges: OrderCharges = OrderCharges(),
    /** Venta de mostrador: cómo se cobró. */
    val tender: Tender? = null,
) {
    val subtotalCents: Long get() = lines.sumOf { Math.multiplyExact(it.unitCents, it.quantity.toLong()) }
}
