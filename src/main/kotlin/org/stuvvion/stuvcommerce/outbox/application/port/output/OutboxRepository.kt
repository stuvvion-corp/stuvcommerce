package org.stuvvion.stuvcommerce.outbox.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.outbox.domain.model.OutboxEvent

interface OutboxRepository {
    suspend fun insert(e: OutboxEvent)
    /** `FOR UPDATE SKIP LOCKED`: varias instancias del relé no se pisan. Debe ejecutarse dentro de una transacción. */
    suspend fun claimBatch(limit: Int): List<OutboxEvent>
    suspend fun markPublished(id: UUID, at: Instant)
}
