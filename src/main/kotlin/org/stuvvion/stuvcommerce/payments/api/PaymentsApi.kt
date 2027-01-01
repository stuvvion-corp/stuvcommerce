package org.stuvvion.stuvcommerce.payments.api

import org.stuvvion.stuvcommerce.shared.domain.TaxedAmount
import org.stuvvion.stuvcommerce.shared.domain.Tender
import java.util.UUID

sealed interface ChargeResult {
    data class Captured(val gatewayRef: String) : ChargeResult
    /** Rechazo definitivo (tarjeta declinada…): no se reintenta; la saga compensa. */
    data class Declined(val reason: String) : ChargeResult
    /** La pasarela no llegó a procesar el cobro: es seguro volver a intentarlo. */
    data class Unavailable(val reason: String) : ChargeResult
    /** Pudo haberse cobrado y aún no se sabe: se consulta o se espera el aviso, pero NUNCA se vuelve a cobrar. */
    data object Unconfirmed : ChargeResult
    /** El comprador aún no paga en la página de la pasarela: se espera sin gastar reintentos. */
    data object AwaitingBuyer : ChargeResult
}

interface PaymentsApi {
    /** ¿Puede cobrar esta organización? false si le falta configurar su cuenta en la pasarela. */
    suspend fun ready(organizationId: UUID): Boolean
    /** Idempotente por (organización, ref): repetir la llamada devuelve el mismo resultado y no cobra dos veces. */
    suspend fun charge(organizationId: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, paymentToken: String, customerEmail: String, taxed: List<TaxedAmount> = emptyList()): ChargeResult
    /** Deja constancia de un cobro hecho en el mostrador, sin pasar por la pasarela. Idempotente por (organización, ref). */
    suspend fun recordOffline(organizationId: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, method: Tender): ChargeResult
    /** Dónde paga el comprador, mientras el pago esté sin confirmar. null si se cobra sin salir de la tienda. */
    suspend fun redirectUrl(organizationId: UUID, ref: UUID): String? = null
    /** Devuelve true si el pago queda reembolsado o nunca se capturó; false si hay que reintentar. */
    suspend fun refund(organizationId: UUID, ref: UUID): Boolean
}

/** Avisa a quien inició el cobro de que un pago sin confirmar ya tiene resultado. */
interface PaymentOutcomeListener {
    suspend fun onPaymentResolved(organizationId: UUID, ref: UUID)
}
