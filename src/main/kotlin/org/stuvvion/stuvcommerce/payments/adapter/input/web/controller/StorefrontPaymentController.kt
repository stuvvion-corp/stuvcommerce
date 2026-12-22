package org.stuvvion.stuvcommerce.payments.adapter.input.web.controller

import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.response.StorefrontPaymentConfigResponse
import org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.payments.application.port.input.QueryPaymentConfig
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

/** Configuración pública para tokenizar la tarjeta en el navegador. 404 si la tienda aún no puede cobrar. */
@RestController
@RequestMapping("/store/v1/payment-config")
class StorefrontPaymentController(private val config: QueryPaymentConfig) {
    @GetMapping
    suspend fun get(auth: Authentication): StorefrontPaymentConfigResponse =
        config.storefront(auth.organizationId())?.toResponse() ?: throw NotFoundException("payments are not configured")
}
