package org.stuvvion.stuvcommerce.saga.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.saga.domain.model.SagaState

data class StepLogEntry(val step: String, val direction: String, val outcome: String, val detail: String?, val at: Instant)

interface SagaRepository {
    /** INSERT … ON CONFLICT (org, idempotency_key) DO NOTHING. Devuelve (estado vigente, true si lo creó esta llamada). */
    suspend fun insertIfAbsent(state: SagaState): Pair<SagaState, Boolean>
    suspend fun find(org: UUID, id: UUID): SagaState?
    suspend fun findDue(now: Instant, limit: Int): List<UUID>
    /** Arrendamiento: solo UNA instancia obtiene la saga; si muere, `next_attempt_at` vence y otra la recoge. Devuelve el estado ya con la versión incrementada. */
    suspend fun claim(id: UUID, now: Instant, leaseUntil: Instant): SagaState?
    /** Optimistic locking: false si otra instancia modificó la saga (arrendamiento perdido). */
    suspend fun update(state: SagaState): Boolean
    suspend fun appendLog(sagaId: UUID, step: String, direction: String, outcome: String, detail: String?, at: Instant)
    suspend fun history(org: UUID, id: UUID): List<StepLogEntry>
    suspend fun stuck(org: UUID, limit: Int): List<SagaState>
}
