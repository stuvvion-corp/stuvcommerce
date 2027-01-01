package org.stuvvion.stuvcommerce.payments.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.payments.domain.model.Payment
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentStatus

interface PaymentRepository {
    suspend fun find(org: UUID, ref: UUID): Payment?
    suspend fun findById(org: UUID, id: UUID): Payment?
    suspend fun list(org: UUID, status: PaymentStatus?, limit: Int, before: Instant?): List<Payment>
    /** INSERT … ON CONFLICT (org, ref) DO NOTHING en PENDING; devuelve el registro vigente. */
    suspend fun insertIfAbsent(org: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, now: Instant): Payment
    /** Reserva el envío a la pasarela: true solo para quien lo consigue. Se confirma ANTES de llamarla. */
    suspend fun claimSend(org: UUID, id: UUID, now: Instant): Boolean
    /** La pasarela no llegó a procesarlo: se podrá volver a enviar. */
    suspend fun releaseSend(org: UUID, id: UUID, now: Instant)
    suspend fun setRedirect(org: UUID, id: UUID, gatewayRef: String, url: String, now: Instant)
    /** Cambia de estado solo si sigue en [from]; false si otro proceso lo resolvió antes. */
    suspend fun transition(org: UUID, id: UUID, from: PaymentStatus, to: PaymentStatus, gatewayRef: String?, detail: String?, now: Instant): Boolean
}
