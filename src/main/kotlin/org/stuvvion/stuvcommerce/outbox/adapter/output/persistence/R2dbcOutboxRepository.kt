package org.stuvvion.stuvcommerce.outbox.adapter.output.persistence

import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.outbox.application.port.output.OutboxRepository
import org.stuvvion.stuvcommerce.outbox.domain.model.OutboxEvent
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcOutboxRepository(private val db: DatabaseClient) : OutboxRepository {

    override suspend fun insert(e: OutboxEvent) {
        db.sql("INSERT INTO outbox_event (id, org_id, aggregate_id, type, payload, created_at) VALUES (:id,:org,:agg,:t,:p,:at)")
            .bind("id", e.id).bind("org", e.organizationId).bind("agg", e.aggregateId).bind("t", e.type).bind("p", e.payload).bind("at", e.createdAt.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun claimBatch(limit: Int): List<OutboxEvent> =
        db.sql("SELECT * FROM outbox_event WHERE published_at IS NULL ORDER BY created_at, id LIMIT :n FOR UPDATE SKIP LOCKED").bind("n", limit)
            .map { r, _ -> OutboxEvent(r.get("id", UUID::class.java)!!, r.get("org_id", UUID::class.java)!!, r.get("aggregate_id", UUID::class.java)!!, r.get("type", String::class.java)!!, r.get("payload", String::class.java)!!, r.instant("created_at")!!) }
            .flow().toList()

    override suspend fun markPublished(id: UUID, at: Instant) {
        db.sql("UPDATE outbox_event SET published_at = :at WHERE id = :id").bind("at", at.utc()).bind("id", id).fetch().awaitRowsUpdated()
    }
}
