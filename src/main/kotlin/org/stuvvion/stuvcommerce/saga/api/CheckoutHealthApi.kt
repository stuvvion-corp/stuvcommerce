package org.stuvvion.stuvcommerce.saga.api

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.TimeBucket

data class CheckoutTotals(val total: Long, val completed: Long, val failed: Long, val underReview: Long, val inProgress: Long)
/** Desde que el comprador paga hasta que el pedido queda confirmado. null si no hubo compras completadas. */
data class CheckoutDuration(val p50Ms: Long?, val p95Ms: Long?)
data class CheckoutPoint(val at: Instant, val total: Long, val completed: Long, val failed: Long)
data class CheckoutFailure(val reason: String, val count: Long)

/** Cómo van las compras de una organización, contadas por su fecha de inicio. */
interface CheckoutHealthApi {
    suspend fun totals(organizationId: UUID, from: Instant, to: Instant): CheckoutTotals
    suspend fun duration(organizationId: UUID, from: Instant, to: Instant): CheckoutDuration
    /** Incluye los tramos sin compras. */
    suspend fun series(organizationId: UUID, from: Instant, to: Instant, bucket: TimeBucket): List<CheckoutPoint>
    suspend fun failures(organizationId: UUID, from: Instant, to: Instant, limit: Int): List<CheckoutFailure>
    /** Compras detenidas a la espera de una persona, sin importar la fecha. */
    suspend fun awaitingPerson(organizationId: UUID): Long
}
