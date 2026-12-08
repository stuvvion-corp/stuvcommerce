package org.stuvvion.stuvcommerce.catalog.adapter.input.web.controller

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.request.CreateProductRequest
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.request.UpdateProductRequest
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.ProductPageResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.ProductResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.catalog.application.port.input.ManageCatalog
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

@RestController
@RequestMapping("/api/v1/admin/products")
class AdminCatalogController(private val catalog: ManageCatalog) {

    @GetMapping
    suspend fun list(auth: Authentication, @RequestParam(defaultValue = "50") limit: Int, @RequestParam(required = false) after: String?): ProductPageResponse {
        val items = catalog.list(auth.organizationId(), limit, after)
        return ProductPageResponse(items.map { it.toResponse() }, if (items.size == limit.coerceIn(1, 200)) items.last().sku else null)
    }

    @GetMapping("/{sku}")
    suspend fun get(auth: Authentication, @PathVariable sku: String): ProductResponse = catalog.get(auth.organizationId(), sku).toResponse()

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun create(auth: Authentication, @Valid @RequestBody body: CreateProductRequest): ProductResponse {
        auth.requireOwner()
        return catalog.create(auth.organizationId(), body.sku, body.name, body.priceCents, body.currency).toResponse()
    }

    @PatchMapping("/{sku}")
    suspend fun update(auth: Authentication, @PathVariable sku: String, @Valid @RequestBody body: UpdateProductRequest): ProductResponse {
        auth.requireOwner()
        return catalog.update(auth.organizationId(), sku, body.name, body.priceCents, body.active).toResponse()
    }
}
