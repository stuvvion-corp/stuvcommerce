package org.stuvvion.stuvcommerce.notifications.adapter.input.web.controller

import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.stuvvion.stuvcommerce.notifications.adapter.input.web.dto.request.MailSettingsRequest
import org.stuvvion.stuvcommerce.notifications.adapter.input.web.dto.response.MailSettingsResponse
import org.stuvvion.stuvcommerce.notifications.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.notifications.application.port.input.ManageMailSettings
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

/** Correos de los pedidos: al comprador (confirmado, enviado, entregado, reembolsado) y al comercio (pedido nuevo). */
@RestController
@RequestMapping("/api/v1/admin/mail-settings")
class AdminMailSettingsController(private val settings: ManageMailSettings) {
    @GetMapping
    suspend fun get(auth: Authentication): MailSettingsResponse = settings.get(auth.organizationId()).toResponse(settings.available)

    @PutMapping
    suspend fun save(auth: Authentication, @RequestBody body: MailSettingsRequest): MailSettingsResponse {
        auth.requireOwner()
        val current = settings.get(auth.organizationId())
        return settings.save(auth.organizationId(), body.toSettings(current)).toResponse(settings.available)
    }
}
