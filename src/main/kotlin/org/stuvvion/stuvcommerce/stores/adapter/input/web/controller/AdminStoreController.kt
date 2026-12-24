package org.stuvvion.stuvcommerce.stores.adapter.input.web.controller

import jakarta.validation.Valid
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner
import org.stuvvion.stuvcommerce.stores.adapter.input.web.dto.request.CreateStoreRequest
import org.stuvvion.stuvcommerce.stores.adapter.input.web.dto.request.UpdateStoreRequest
import org.stuvvion.stuvcommerce.stores.adapter.input.web.dto.response.StoreResponse
import org.stuvvion.stuvcommerce.stores.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.stores.application.port.input.ManageStores
import org.stuvvion.stuvcommerce.stores.application.port.input.NewStore
import org.stuvvion.stuvcommerce.stores.application.port.input.StoreChanges

@RestController
@RequestMapping("/api/v1/admin/stores")
class AdminStoreController(private val stores: ManageStores) {

    @GetMapping
    suspend fun list(auth: Authentication): List<StoreResponse> = stores.list(auth.organizationId()).map { it.toResponse() }

    @GetMapping("/{id}")
    suspend fun get(auth: Authentication, @PathVariable id: UUID): StoreResponse = stores.get(auth.organizationId(), id).toResponse()

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun create(auth: Authentication, @Valid @RequestBody body: CreateStoreRequest): StoreResponse {
        auth.requireOwner()
        return stores.create(auth.organizationId(), NewStore(body.code, body.name, body.defaultCurrency, body.defaultLocale, body.timezone)).toResponse()
    }

    @PatchMapping("/{id}")
    suspend fun update(auth: Authentication, @PathVariable id: UUID, @Valid @RequestBody body: UpdateStoreRequest): StoreResponse {
        auth.requireOwner()
        return stores.update(auth.organizationId(), id, StoreChanges(body.name, body.defaultCurrency, body.defaultLocale, body.timezone, body.active, body.displayRates)).toResponse()
    }
}
