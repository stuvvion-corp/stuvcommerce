package org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.orders.domain.model.Order

data class OrderLineResponse(val sku: String, val name: String, val quantity: Int, val unitCents: Long)
data class OrderResponse(val id: UUID, val status: String, val customerEmail: String, val currency: String, val totalCents: Long, val cancelReason: String?, val lines: List<OrderLineResponse>, val createdAt: Instant)
data class OrderPageResponse(val items: List<OrderResponse>, val nextBefore: Instant?)

fun Order.toResponse() = OrderResponse(id, status.name, customerEmail, currency, totalCents, cancelReason, lines.map { OrderLineResponse(it.sku, it.name, it.quantity, it.unitCents) }, createdAt)
