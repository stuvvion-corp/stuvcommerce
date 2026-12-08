package org.stuvvion.stuvcommerce.outbox.domain.model

import java.time.Instant
import java.util.UUID

data class OutboxEvent(val id: UUID, val organizationId: UUID, val aggregateId: UUID, val type: String, val payload: String, val createdAt: Instant)
