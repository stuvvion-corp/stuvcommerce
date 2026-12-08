package org.stuvvion.stuvcommerce.outbox.application.service

import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.outbox.api.OutboxApi
import org.stuvvion.stuvcommerce.outbox.application.port.output.EventPublisher
import org.stuvvion.stuvcommerce.outbox.application.port.output.OutboxRepository
import org.stuvvion.stuvcommerce.outbox.domain.model.OutboxEvent
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner

class OutboxService(
    private val repo: OutboxRepository,
    private val publisher: EventPublisher,
    private val tx: TransactionRunner,
    private val clock: Clock,
) : OutboxApi {

    override suspend fun append(organizationId: UUID, aggregateId: UUID, type: String, payload: String) =
        repo.insert(OutboxEvent(UUID.randomUUID(), organizationId, aggregateId, type, payload, clock.instant()))

    /** Publica un lote. Si un evento falla, se detiene (conserva el orden) y queda pendiente para el próximo ciclo. Devuelve cuántos publicó. */
    suspend fun relayOnce(batchSize: Int): Int = tx.inTransaction {
        var published = 0
        for (e in repo.claimBatch(batchSize)) {
            try { publisher.publish(e) } catch (ex: Exception) { break }
            repo.markPublished(e.id, clock.instant())
            published++
        }
        published
    }
}
