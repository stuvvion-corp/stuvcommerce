package org.stuvvion.stuvcommerce.payments.application.port.output

import java.util.UUID
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayIntegration
import org.stuvvion.stuvcommerce.payments.domain.model.IntegrationSettings

/** Dónde se guardan y usan las credenciales de las pasarelas. */
interface IntegrationDirectory {
    suspend fun list(organizationId: UUID): List<GatewayIntegration>
    suspend fun save(organizationId: UUID, provider: String, settings: IntegrationSettings): GatewayIntegration
}

/** Conectores que STUVVION ofrece a la organización; null si no se pudo saber. */
fun interface ConnectorCatalog {
    suspend fun allowed(organizationId: UUID): Set<String>?
}
