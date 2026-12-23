package org.stuvvion.stuvcommerce.promotions.adapter.input.web.controller

import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.promotions.adapter.input.web.dto.request.DiscountRequest
import org.stuvvion.stuvcommerce.promotions.adapter.input.web.dto.response.DiscountResponse
import org.stuvvion.stuvcommerce.promotions.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.promotions.application.port.input.ManageDiscounts
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

/** Códigos de descuento. No se borran, porque los pedidos los mencionan: se desactivan. */
@RestController
@RequestMapping("/api/v1/admin/discounts")
class AdminDiscountController(private val discounts: ManageDiscounts) {
    @GetMapping
    suspend fun list(auth: Authentication): List<DiscountResponse> = discounts.list(auth.organizationId()).map { it.toResponse() }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun create(auth: Authentication, @RequestBody body: DiscountRequest): DiscountResponse {
        auth.requireOwner()
        return discounts.create(auth.organizationId(), body.toInput()).toResponse()
    }

    @PutMapping("/{id}")
    suspend fun update(auth: Authentication, @PathVariable id: UUID, @RequestBody body: DiscountRequest): DiscountResponse {
        auth.requireOwner()
        return discounts.update(auth.organizationId(), id, body.toInput()).toResponse()
    }
}
