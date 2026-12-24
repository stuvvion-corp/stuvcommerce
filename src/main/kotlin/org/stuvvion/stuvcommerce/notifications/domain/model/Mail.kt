package org.stuvvion.stuvcommerce.notifications.domain.model

import java.time.Duration
import java.time.Instant
import java.util.UUID

/** NEW_ORDER es para el comercio; los demás, para el comprador. */
// orderId es la referencia del correo: el pedido, el carrito o un id propio al recuperar la contraseña.
enum class MailKind { CONFIRMED, SHIPPED, DELIVERED, REFUNDED, NEW_ORDER, PASSWORD_RESET, CART_REMINDER }

data class MailContent(val subject: String, val html: String, val text: String)

/** Correo en cola. El destinatario y el contenido se borran al enviarlo o al desistir. */
data class Mail(
    val id: UUID, val organizationId: UUID, val orderId: UUID, val kind: MailKind, val to: String, val senderName: String, val replyTo: String?,
    val content: MailContent, val attempts: Int, val createdAt: Instant,
)

/** [contactEmail]: recibe los avisos de pedido nuevo y las respuestas de los compradores. Sin [senderName] se usa el nombre de la tienda. */
data class MailSettings(
    val contactEmail: String? = null, val senderName: String? = null, val customerEmails: Boolean = true, val merchantEmails: Boolean = true,
    /** Aviso de carrito abandonado; lo activa el comercio y además cada comprador debe permitirlo. */
    val cartReminders: Boolean = false,
)

/** Espera antes de cada reintento; null = desistir. Todo cabe en las 24 h que el proveedor recuerda la clave de idempotencia. */
fun retryDelay(attempts: Int): Duration? = listOf(1L, 5, 30, 120, 480).getOrNull(attempts - 1)?.let(Duration::ofMinutes)
