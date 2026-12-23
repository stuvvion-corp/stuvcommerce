package org.stuvvion.stuvcommerce.shipping.adapter.input.web.controller

import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner
import org.stuvvion.stuvcommerce.shipping.adapter.input.web.dto.request.ShippingRateRequest
import org.stuvvion.stuvcommerce.shipping.adapter.input.web.dto.response.ShippingRateResponse
import org.stuvvion.stuvcommerce.shipping.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.shipping.application.port.input.ManageShippingRates

/** Tarifas de envío. En cuanto hay una activa, pagar exige elegir una que llegue al destino. Para retirarla se desactiva. */
@RestController
@RequestMapping("/api/v1/admin/shipping-rates")
class AdminShippingRateController(private val rates: ManageShippingRates) {
    @GetMapping
    suspend fun list(auth: Authentication): List<ShippingRateResponse> = rates.list(auth.organizationId()).map { it.toResponse() }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun create(auth: Authentication, @RequestBody body: ShippingRateRequest): ShippingRateResponse {
        auth.requireOwner()
        return rates.create(auth.organizationId(), body.toInput()).toResponse()
    }

    @PutMapping("/{id}")
    suspend fun update(auth: Authentication, @PathVariable id: UUID, @RequestBody body: ShippingRateRequest): ShippingRateResponse {
        auth.requireOwner()
        return rates.update(auth.organizationId(), id, body.toInput()).toResponse()
    }
}
