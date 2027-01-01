package org.stuvvion.stuvcommerce.payments.adapter.output.gateway

import java.time.Duration
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.reactor.awaitSingle
import org.slf4j.LoggerFactory
import org.springframework.web.reactive.function.client.WebClient
import org.stuvvion.stuvcommerce.payments.application.port.output.ConnectorCatalog
import tools.jackson.databind.json.JsonMapper

/** Catálogo que STUVVION administra en Manager (`GET /api/v1/organizations/{org}/integrations`). [web] ya apunta a Management. */
class ManagementConnectorCatalog(private val web: WebClient, private val token: suspend (Boolean) -> String) : ConnectorCatalog {
    private val log = LoggerFactory.getLogger(javaClass)

    override suspend fun allowed(organizationId: UUID): Set<String>? = try {
        val bearer = token(false)
        val body = web.get().uri("/api/v1/organizations/{org}/integrations", organizationId).headers { it.setBearerAuth(bearer) }
            .retrieve().bodyToMono(String::class.java).timeout(Duration.ofSeconds(5)).awaitSingle()
        JsonMapper().readTree(body).toList().filter { it.path("eligible").asBoolean(false) }.map { it.path("integration").path("key").stringValue() }.toSet()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.warn("connector catalog not read: {}", e.javaClass.simpleName)
        null
    }
}
