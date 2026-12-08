package org.stuvvion.stuvcommerce.saga.adapter.input.web.controller

import java.util.UUID
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.CheckoutResponse
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.StepLogResponse
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.saga.application.port.input.ManageSagas
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

/** Operación: checkouts atascados (reintentos agotados), su historial de pasos y reanudación manual. */
@RestController
@RequestMapping("/api/v1/admin/checkouts")
class AdminCheckoutController(private val sagas: ManageSagas) {
    @GetMapping("/stuck")
    suspend fun stuck(auth: Authentication, @RequestParam(defaultValue = "50") limit: Int): List<CheckoutResponse> =
        sagas.stuck(auth.organizationId(), limit).map { it.toResponse() }

    @GetMapping("/{id}/history")
    suspend fun history(auth: Authentication, @PathVariable id: UUID): List<StepLogResponse> = sagas.history(auth.organizationId(), id).map { it.toResponse() }

    @PostMapping("/{id}/resume")
    suspend fun resume(auth: Authentication, @PathVariable id: UUID): CheckoutResponse {
        auth.requireOwner()
        return sagas.resume(auth.organizationId(), id).toResponse()
    }
}
