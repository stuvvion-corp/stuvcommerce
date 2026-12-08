package org.stuvvion.stuvcommerce.payments.api

import java.util.UUID

sealed interface ChargeResult {
    data class Captured(val gatewayRef: String) : ChargeResult
    /** Rechazo definitivo (tarjeta declinada…): no se reintenta; la saga compensa. */
    data class Declined(val reason: String) : ChargeResult
    /** Fallo transitorio (pasarela caída, timeout): se reintenta con la misma clave de idempotencia. */
    data class Unavailable(val reason: String) : ChargeResult
}

interface PaymentsApi {
    /** Idempotente por (organización, ref): la misma `ref` es la clave de idempotencia ante la pasarela. */
    suspend fun charge(organizationId: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, paymentToken: String): ChargeResult
    /** Devuelve true si el pago queda reembolsado o nunca se capturó; false si hay que reintentar. */
    suspend fun refund(organizationId: UUID, ref: UUID): Boolean
}
