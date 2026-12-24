package org.stuvvion.stuvcommerce.notifications.api

import java.util.UUID

enum class OrderEvent { CONFIRMED, SHIPPED, DELIVERED, REFUNDED }

data class NoticeLine(val name: String, val quantity: Int, val totalCents: Long)
/** Lo que cuentan los correos de un pedido. */
data class OrderNotice(
    val orderId: UUID, val customerEmail: String, val currency: String, val lines: List<NoticeLine>,
    val subtotalCents: Long, val discountCents: Long, val discountCode: String?, val shippingCents: Long, val shippingMethod: String?, val totalCents: Long,
    val carrier: String? = null, val tracking: String? = null, val trackingUrl: String? = null, val giftCardCents: Long = 0,
)

interface NotificationsApi {
    /** false: esta instalación no puede enviar correo. */
    val available: Boolean
    /** Código para cambiar la contraseña de la cuenta del comprador. */
    suspend fun passwordReset(organizationId: UUID, email: String, code: String)
    /** Organizaciones que activaron el aviso de carrito abandonado; vacío si no hay proveedor de correo. */
    suspend fun cartReminderOrganizations(): List<UUID>
    /** Aviso de carrito abandonado; sale una sola vez por carrito. */
    suspend fun cartReminder(organizationId: UUID, cartId: UUID, email: String, lines: List<NoticeLine>, currency: String)
    /** Deja los correos en cola, en la misma transacción que cambia el pedido. Cada uno sale una sola vez por pedido aunque se repita la llamada. */
    suspend fun order(organizationId: UUID, event: OrderEvent, notice: OrderNotice)
}
