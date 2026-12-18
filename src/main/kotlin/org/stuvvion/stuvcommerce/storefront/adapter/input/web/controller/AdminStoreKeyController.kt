package org.stuvvion.stuvcommerce.storefront.adapter.input.web.controller

import jakarta.validation.Valid
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner
import org.stuvvion.stuvcommerce.storefront.adapter.input.web.dto.request.CreateStoreKeyRequest
import org.stuvvion.stuvcommerce.storefront.adapter.input.web.dto.response.CreatedStoreKeyResponse
import org.stuvvion.stuvcommerce.storefront.adapter.input.web.dto.response.StoreKeyResponse
import org.stuvvion.stuvcommerce.storefront.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.storefront.application.port.input.ManageStoreKeys

@RestController
@RequestMapping("/api/v1/admin/store-keys")
class AdminStoreKeyController(private val keys: ManageStoreKeys) {
    @GetMapping
    suspend fun list(auth: Authentication): List<StoreKeyResponse> = keys.list(auth.organizationId()).map { it.toResponse() }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun create(auth: Authentication, @Valid @RequestBody body: CreateStoreKeyRequest): CreatedStoreKeyResponse {
        auth.requireOwner()
        val c = keys.create(auth.organizationId(), body.label, body.storeId)
        return CreatedStoreKeyResponse(c.key.id, c.key.label, c.key.storeId, c.rawKey)
    }

    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun revoke(auth: Authentication, @PathVariable id: UUID) {
        auth.requireOwner()
        keys.revoke(auth.organizationId(), id)
    }
}
