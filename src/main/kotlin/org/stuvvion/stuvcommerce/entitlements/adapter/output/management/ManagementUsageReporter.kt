package org.stuvvion.stuvcommerce.entitlements.adapter.output.management

import java.time.Clock
import java.util.UUID
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.awaitBody
import org.slf4j.LoggerFactory
import org.stuvvion.stuvcommerce.entitlements.api.UsageReporter

/** POST /api/v1/usage/events. Idempotente por eventId: reintentar el mismo evento no duplica consumo. */
class ManagementUsageReporter(
    private val web: WebClient,
    private val tokens: ServiceTokenProvider,
    private val appKey: String,
    private val clock: Clock,
) : UsageReporter {
    private val log = LoggerFactory.getLogger(javaClass)

    /**
     * Errores de red/HTTP → excepción (el outbox reintenta). Un evento RECHAZADO por Management (p. ej. periodo cerrado) no se arregla reintentando:
     * se registra el código (sin datos) y se da por entregado para no bloquear la cola.
     */
    override suspend fun report(organizationId: UUID, eventId: UUID, metric: String, quantity: Long, unit: String) {
        val event = mapOf(
            "eventId" to eventId.toString(), "organizationId" to organizationId.toString(), "appKey" to appKey,
            "metric" to metric, "kind" to "USAGE", "quantity" to quantity, "unit" to unit,
            "occurredAt" to clock.instant().toString(), "correlationId" to "outbox-$eventId",
        )
        val token = tokens.token()
        web.post().uri("/api/v1/usage/events").headers { it.setBearerAuth(token) }
            .bodyValue(mapOf("events" to listOf(event))).retrieve().awaitBody<Map<String, Any?>>()
            .let { body ->
                (body["rejected"] as? List<*>).orEmpty().forEach { log.error("usage event {} rejected by Management: {}", eventId, (it as? Map<*, *>)?.get("code")) }
            }
    }
}
