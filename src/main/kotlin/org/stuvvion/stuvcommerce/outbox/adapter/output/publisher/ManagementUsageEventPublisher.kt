package org.stuvvion.stuvcommerce.outbox.adapter.output.publisher

import org.slf4j.LoggerFactory
import org.stuvvion.stuvcommerce.entitlements.api.UsageReporter
import org.stuvvion.stuvcommerce.outbox.api.EventTypes
import org.stuvvion.stuvcommerce.outbox.application.port.output.EventPublisher
import org.stuvvion.stuvcommerce.outbox.domain.model.OutboxEvent

/**
 * `checkout.completed` → un pedido consumido en Management (eventId = id del outbox → idempotente ante reintentos).
 * Los demás eventos se registran (sin datos personales) para monitorización; las alertas salen de `checkout.stuck`.
 */
class ManagementUsageEventPublisher(private val usage: UsageReporter) : EventPublisher {
    private val log = LoggerFactory.getLogger(javaClass)

    override suspend fun publish(event: OutboxEvent) {
        when (event.type) {
            EventTypes.CHECKOUT_COMPLETED -> usage.report(event.organizationId, event.id, "ecommerce.orders", 1, "order")
            EventTypes.CHECKOUT_STUCK -> log.error("checkout requires manual intervention org={} saga={}", event.organizationId, event.aggregateId)
            else -> log.info("event {} org={} aggregate={}", event.type, event.organizationId, event.aggregateId)
        }
    }
}
