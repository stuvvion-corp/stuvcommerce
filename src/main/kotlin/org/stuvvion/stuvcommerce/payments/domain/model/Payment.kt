package org.stuvvion.stuvcommerce.payments.domain.model

import java.time.Instant
import java.util.UUID

/** REVIEW: la pasarela cobró algo que no cuadra con el pedido; lo resuelve una persona. */
enum class PaymentStatus { PENDING, CAPTURED, DECLINED, REFUNDED, REVIEW }

data class Payment(
    val id: UUID, val organizationId: UUID, val ref: UUID, val orderId: UUID, val amountCents: Long, val currency: String, val status: PaymentStatus,
    /** true desde justo antes de llamar a la pasarela. PENDING + sent = pudo haberse cobrado. */
    val sent: Boolean, val gatewayRef: String?, val detail: String?, val createdAt: Instant,
    /** Página donde paga el comprador, si la pasarela cobra fuera de la tienda. */
    val redirectUrl: String? = null,
)

/** Estado real de una transacción según la pasarela. */
data class GatewayTransaction(val gatewayRef: String, val state: State, /** Id del pago con el que se envió (`dev_reference`). */ val reference: String?, val amountCents: Long?, val detail: String?) {
    enum class State { CAPTURED, DECLINED, REFUNDED, PENDING }
}

/** Qué hacer con un pago al conocer el estado real de su transacción. Función pura: la usan el aviso de la pasarela, la consulta y la resolución manual. */
object PaymentSettlement {
    data class Change(val status: PaymentStatus, val gatewayRef: String, val detail: String?)

    fun decide(p: Payment, t: GatewayTransaction): Change? {
        val other = p.gatewayRef != null && p.gatewayRef != t.gatewayRef
        return when (t.state) {
            GatewayTransaction.State.PENDING -> null
            GatewayTransaction.State.CAPTURED -> when {
                p.status == PaymentStatus.CAPTURED && other -> Change(PaymentStatus.REVIEW, p.gatewayRef!!, "duplicate_capture:${t.gatewayRef}")
                p.status == PaymentStatus.DECLINED -> Change(PaymentStatus.REVIEW, t.gatewayRef, "late_capture")
                p.status != PaymentStatus.PENDING -> null
                t.amountCents != p.amountCents -> Change(PaymentStatus.REVIEW, t.gatewayRef, "amount_mismatch:${t.amountCents ?: "?"}")
                else -> Change(PaymentStatus.CAPTURED, t.gatewayRef, null)
            }
            GatewayTransaction.State.DECLINED -> if (p.status == PaymentStatus.PENDING && !other) Change(PaymentStatus.DECLINED, t.gatewayRef, t.detail ?: "declined") else null
            GatewayTransaction.State.REFUNDED -> when {
                other || p.status == PaymentStatus.REFUNDED || p.status == PaymentStatus.DECLINED -> null
                // Cobrado y devuelto antes de que lo supiéramos: para el pedido equivale a no haberse cobrado.
                p.status == PaymentStatus.PENDING -> Change(PaymentStatus.DECLINED, t.gatewayRef, "refunded_at_gateway")
                else -> Change(PaymentStatus.REFUNDED, t.gatewayRef, p.detail)
            }
        }
    }
}
