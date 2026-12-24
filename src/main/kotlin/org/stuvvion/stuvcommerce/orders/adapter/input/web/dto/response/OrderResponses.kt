package org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.orders.domain.model.Order
import org.stuvvion.stuvcommerce.shipping.api.ShipmentView

data class OrderLineResponse(val sku: String, val name: String, val quantity: Int, val unitCents: Long)
/** `status`: CREATED (por preparar), SHIPPED, DELIVERED o CANCELLED. */
data class ShipmentResponse(
    val status: String, val carrier: String?, val tracking: String?, val trackingUrl: String?, val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String,
    val shippedAt: Instant?, val deliveredAt: Instant?,
)
/** `totalCents` = `subtotalCents` − `discountCents` + `shippingCents`. De él, `giftCardCents` se pagó con tarjeta regalo. */
data class OrderResponse(
    val id: UUID, val status: String, val customerEmail: String, val currency: String, val subtotalCents: Long, val discountCents: Long, val discountCode: String?,
    val shippingCents: Long, val shippingMethod: String?, val totalCents: Long, val cancelReason: String?, val lines: List<OrderLineResponse>, val shipment: ShipmentResponse?, val createdAt: Instant, val giftCardCents: Long = 0,
    /** Venta de mostrador (CASH, CARD_TERMINAL o TRANSFER); null = compra en línea. */
    val tender: String? = null,
)
data class OrderPageResponse(val items: List<OrderResponse>, val nextBefore: Instant?)

fun Order.toResponse(shipment: ShipmentView?) = OrderResponse(
    id, status.name, customerEmail, currency, subtotalCents, charges.discountCents, charges.discountCode, charges.shippingCents, charges.shippingMethod, totalCents, cancelReason,
    lines.map { OrderLineResponse(it.sku, it.name, it.quantity, it.unitCents) },
    shipment?.let { s -> ShipmentResponse(s.status, s.carrier, s.tracking, s.trackingUrl, s.address.recipient, s.address.line1, s.address.city, s.address.postalCode, s.address.country, s.shippedAt, s.deliveredAt) },
    createdAt, charges.giftCardCents, tender?.name,
)
