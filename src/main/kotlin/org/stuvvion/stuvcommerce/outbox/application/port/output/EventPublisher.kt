package org.stuvvion.stuvcommerce.outbox.application.port.output

import org.stuvvion.stuvcommerce.outbox.domain.model.OutboxEvent

/** Entrega al-menos-una-vez: el destino debe ser idempotente por `event.id`. Lanza si no pudo entregar. */
interface EventPublisher {
    suspend fun publish(event: OutboxEvent)
}
