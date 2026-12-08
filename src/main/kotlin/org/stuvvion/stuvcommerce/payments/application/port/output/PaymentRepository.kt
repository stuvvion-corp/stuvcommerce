package org.stuvvion.stuvcommerce.payments.application.port.output

import java.time.Instant
import java.util.UUID

data class PaymentRecord(val id: UUID, val ref: UUID, val status: String, val gatewayRef: String?, val detail: String?)

interface PaymentRepository {
    suspend fun find(org: UUID, ref: UUID): PaymentRecord?
    /** INSERT … ON CONFLICT (org, ref) DO NOTHING; devuelve el registro vigente. */
    suspend fun insertIfAbsent(org: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, status: String, gatewayRef: String?, detail: String?, now: Instant): PaymentRecord
    suspend fun markRefunded(org: UUID, ref: UUID, now: Instant)
}
