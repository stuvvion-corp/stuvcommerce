package org.stuvvion.stuvcommerce.orders.domain.model

import java.time.Instant
import java.util.UUID

enum class OrderStatus { PENDING, CONFIRMED, CANCELLED }

data class OrderLine(val sku: String, val name: String, val quantity: Int, val unitCents: Long)

data class Order(
    val id: UUID, val organizationId: UUID, val ref: UUID, val status: OrderStatus, val customerEmail: String,
    val currency: String, val totalCents: Long, val cancelReason: String?, val lines: List<OrderLine>, val createdAt: Instant, val updatedAt: Instant,
    /** Solo si compró con la sesión iniciada. */
    val customerId: UUID? = null,
)
