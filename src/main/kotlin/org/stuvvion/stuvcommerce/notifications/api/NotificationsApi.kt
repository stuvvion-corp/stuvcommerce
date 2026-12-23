package org.stuvvion.stuvcommerce.notifications.api

import java.util.UUID

enum class OrderEvent { CONFIRMED, SHIPPED, DELIVERED, REFUNDED }

data class NoticeLine(val name: String, val quantity: Int, val totalCents: Long)
/** Lo que cuentan los correos de un pedido. */
data class OrderNotice(
    val orderId: UUID, val customerEmail: String, val currency: String, val lines: List<NoticeLine>,
    val subtotalCents: Long, val discountCents: Long, val discountCode: String?, val shippingCents: Long, val shippingMethod: String?, val totalCents: Long,
    val carrier: String? = null, val tracking: String? = null, val trackingUrl: String? = null,
)

interface NotificationsApi {
    /** Deja los correos en cola, en la misma transacción que cambia el pedido. Cada uno sale una sola vez por pedido aunque se repita la llamada. */
    suspend fun order(organizationId: UUID, event: OrderEvent, notice: OrderNotice)
}
