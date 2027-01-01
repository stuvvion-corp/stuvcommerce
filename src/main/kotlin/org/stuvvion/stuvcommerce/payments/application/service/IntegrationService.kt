package org.stuvvion.stuvcommerce.payments.application.service

import java.util.UUID
import org.stuvvion.stuvcommerce.payments.application.port.input.ManageIntegrations
import org.stuvvion.stuvcommerce.payments.application.port.output.ConnectorCatalog
import org.stuvvion.stuvcommerce.payments.application.port.output.IntegrationDirectory
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayIntegration
import org.stuvvion.stuvcommerce.payments.domain.model.IntegrationSettings
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

/**
 * Módulo Integraciones. [directory] es null si el despliegue no cobra a través de STUVVION PAYMENTS: entonces no hay conectores.
 * Sin catálogo (Management caído) se ofrecen todos, para que nadie se quede sin configurar su pasarela.
 */
class IntegrationService(private val directory: IntegrationDirectory?, private val catalog: ConnectorCatalog) : ManageIntegrations {
    override suspend fun list(organizationId: UUID): List<GatewayIntegration> {
        val directory = directory ?: return emptyList()
        val allowed = catalog.allowed(organizationId)
        // Lo ya configurado se sigue viendo aunque se retire del catálogo: si no, no se podría apagar.
        return directory.list(organizationId).filter { it.configured || offered(allowed, it.provider) }
    }

    override suspend fun save(organizationId: UUID, provider: String, settings: IntegrationSettings): GatewayIntegration {
        if (list(organizationId).none { it.provider == provider }) throw NotFoundException("integration not found")
        return directory!!.save(organizationId, provider, settings)
    }

    private fun offered(allowed: Set<String>?, provider: String) = allowed == null || "pasarela-$provider" in allowed
}
