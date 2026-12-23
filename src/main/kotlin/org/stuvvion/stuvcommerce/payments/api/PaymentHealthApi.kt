package org.stuvvion.stuvcommerce.payments.api

import java.time.Instant
import java.util.UUID

data class PaymentTotals(val captured: Long, val declined: Long, val refunded: Long)
data class DeclineReason(val reason: String, val count: Long)
/** Pagos que necesitan a una persona, sin importar la fecha: enviados sin respuesta y cobros que no cuadran con el pedido. */
data class PaymentsAwaitingPerson(val unconfirmed: Long, val review: Long)
/** Avisos de la pasarela. Muchos rechazados suele significar que la clave guardada no es la de la cuenta. */
data class NoticeHealth(val accepted: Long, val rejected: Long, val retried: Long, val lastAcceptedAt: Instant?)

interface PaymentHealthApi {
    suspend fun totals(organizationId: UUID, from: Instant, to: Instant): PaymentTotals
    suspend fun declines(organizationId: UUID, from: Instant, to: Instant, limit: Int): List<DeclineReason>
    suspend fun awaitingPerson(organizationId: UUID): PaymentsAwaitingPerson
    suspend fun notices(organizationId: UUID, from: Instant, to: Instant): NoticeHealth
}
