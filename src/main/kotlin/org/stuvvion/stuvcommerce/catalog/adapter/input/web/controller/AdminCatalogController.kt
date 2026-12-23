package org.stuvvion.stuvcommerce.catalog.adapter.input.web.controller

import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.request.ProductRequest
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.request.ProductStatusRequest
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.ProductPageResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.ProductResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.catalog.application.port.input.ManageCatalog
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductSearch
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductStatus
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

@RestController
@RequestMapping("/api/v1/admin/products")
class AdminCatalogController(private val catalog: ManageCatalog) {

    /** `query` busca en el nombre, la marca y los SKU, sin distinguir tildes ni mayúsculas. */
    @GetMapping
    suspend fun list(
        auth: Authentication, @RequestParam(required = false) query: String?, @RequestParam(required = false) status: ProductStatus?, @RequestParam(required = false) categoryId: UUID?,
        @RequestParam(defaultValue = "1") page: Int, @RequestParam(defaultValue = "50") limit: Int,
    ): ProductPageResponse = catalog.search(auth.organizationId(), ProductSearch(query, status, categoryId, page, limit)).toResponse()

    @GetMapping("/{id}")
    suspend fun get(auth: Authentication, @PathVariable id: UUID): ProductResponse = catalog.get(auth.organizationId(), id).toResponse()

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun create(auth: Authentication, @RequestBody body: ProductRequest): ProductResponse {
        auth.requireOwner()
        return catalog.create(auth.organizationId(), body.toInput()).toResponse()
    }

    /** Sustituye la ficha completa. Las variantes se reconocen por su SKU. */
    @PutMapping("/{id}")
    suspend fun replace(auth: Authentication, @PathVariable id: UUID, @RequestBody body: ProductRequest): ProductResponse {
        auth.requireOwner()
        return catalog.replace(auth.organizationId(), id, body.toInput()).toResponse()
    }

    /** Publicar, ocultar o archivar. */
    @PatchMapping("/{id}")
    suspend fun setStatus(auth: Authentication, @PathVariable id: UUID, @RequestBody body: ProductStatusRequest): ProductResponse {
        auth.requireOwner()
        return catalog.setStatus(auth.organizationId(), id, body.status).toResponse()
    }
}
