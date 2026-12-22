package org.stuvvion.stuvcommerce.customers.adapter.input.web.controller

import jakarta.validation.Valid
import java.time.Instant
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request.UpdateCustomerRequest
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.CustomerDetailResponse
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.CustomerPageResponse
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.CustomerResponse
import org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.customers.application.port.input.ManageCustomers
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

/** Clientes del comercio (con cuenta e invitados). Sus pedidos: `GET /api/v1/admin/orders?email=`. */
@RestController
@RequestMapping("/api/v1/admin/customers")
class AdminCustomerController(private val customers: ManageCustomers) {

    @GetMapping
    suspend fun list(
        auth: Authentication, @RequestParam(defaultValue = "50") limit: Int, @RequestParam(required = false) before: Instant?, @RequestParam(required = false) query: String?,
    ): CustomerPageResponse {
        val items = customers.list(auth.organizationId(), limit, before, query)
        return CustomerPageResponse(items.map { it.toResponse() }, if (items.size == limit.coerceIn(1, 200)) items.last().createdAt else null)
    }

    @GetMapping("/{id}")
    suspend fun get(auth: Authentication, @PathVariable id: UUID): CustomerDetailResponse = customers.get(auth.organizationId(), id).toResponse()

    @PatchMapping("/{id}")
    suspend fun update(auth: Authentication, @PathVariable id: UUID, @Valid @RequestBody body: UpdateCustomerRequest): CustomerResponse {
        auth.requireOwner()
        return customers.update(auth.organizationId(), id, body.name, body.phone).toResponse()
    }

    /** Supresión de datos personales a petición del cliente. No se puede deshacer; los pedidos se conservan. */
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun erase(auth: Authentication, @PathVariable id: UUID) {
        auth.requireOwner()
        customers.erase(auth.organizationId(), id)
    }
}
