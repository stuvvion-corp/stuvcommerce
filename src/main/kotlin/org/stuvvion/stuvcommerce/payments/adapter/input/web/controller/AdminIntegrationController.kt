package org.stuvvion.stuvcommerce.payments.adapter.input.web.controller

import java.util.UUID
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.stuvvion.stuvcommerce.payments.application.port.input.ManageIntegrations
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayIntegration
import org.stuvvion.stuvcommerce.payments.domain.model.IntegrationSettings
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

class IntegrationRequest(val displayName: String, val environment: String, val values: Map<String, String> = emptyMap(), val enabled: Boolean = true)

/** Módulo Integraciones de la tienda: el dueño conecta su pasarela de pago con sus propias credenciales. */
@RestController
@RequestMapping("/api/v1/admin/integrations")
class AdminIntegrationController(private val integrations: ManageIntegrations) {
    @GetMapping
    suspend fun list(auth: Authentication): List<GatewayIntegration> {
        auth.requireOwner()
        return integrations.list(auth.organizationId())
    }

    @PutMapping("/{provider}")
    suspend fun save(auth: Authentication, @PathVariable provider: String, @RequestBody body: IntegrationRequest): GatewayIntegration {
        auth.requireOwner()
        return integrations.save(auth.organizationId(), provider, IntegrationSettings(body.displayName, body.environment, body.values, body.enabled))
    }
}
