package org.stuvvion.stuvcommerce.shipping.api

import java.time.Instant
import java.util.UUID

data class ShippingAddress(val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String)

/** Forma de envío disponible para un destino, con el precio que pagaría esta compra. */
data class ShippingOption(val id: UUID, val name: String, val priceCents: Long, val minDays: Int?, val maxDays: Int?)

/** `required` = el comercio tiene tarifas: hay que elegir una. Sin tarifas, el envío no se cobra ni se elige. */
data class ShippingQuote(val required: Boolean, val options: List<ShippingOption>)

data class ShipmentView(
    val status: String, val carrier: String?, val tracking: String?, val trackingUrl: String?, val address: ShippingAddress, val shippedAt: Instant?, val deliveredAt: Instant?,
)
data class ShipmentUpdate(val delivered: Boolean, val carrier: String?, val tracking: String?, val trackingUrl: String?)

interface ShippingApi {
    suspend fun quote(organizationId: UUID, currency: String, country: String, city: String, orderCents: Long): ShippingQuote
    /** Deja el envío pendiente de preparar. Idempotente por (organización, ref). */
    suspend fun create(organizationId: UUID, ref: UUID, orderId: UUID, address: ShippingAddress)
    /** Anula el envío si aún no salió. Idempotente. */
    suspend fun cancel(organizationId: UUID, ref: UUID)
    /** El comercio lo entregó al transportista o al comprador. */
    suspend fun update(organizationId: UUID, ref: UUID, update: ShipmentUpdate)
    /** Envíos por id de pedido. */
    suspend fun forOrders(organizationId: UUID, orderIds: Collection<UUID>): Map<UUID, ShipmentView>
}
