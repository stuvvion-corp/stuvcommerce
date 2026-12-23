package org.stuvvion.stuvcommerce.catalog.adapter.input.web.controller

import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.request.CategoryRequest
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.CategoryResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.catalog.application.port.input.ManageCategories
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

/** Categorías del catálogo, hasta 5 niveles. */
@RestController
@RequestMapping("/api/v1/admin/categories")
class AdminCategoryController(private val categories: ManageCategories) {
    @GetMapping
    suspend fun list(auth: Authentication): List<CategoryResponse> = categories.list(auth.organizationId()).map { it.toResponse() }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun create(auth: Authentication, @RequestBody body: CategoryRequest): CategoryResponse {
        auth.requireOwner()
        return categories.create(auth.organizationId(), body.toInput()).toResponse()
    }

    @PutMapping("/{id}")
    suspend fun update(auth: Authentication, @PathVariable id: UUID, @RequestBody body: CategoryRequest): CategoryResponse {
        auth.requireOwner()
        return categories.update(auth.organizationId(), id, body.toInput()).toResponse()
    }

    /** Los productos se conservan. */
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    suspend fun delete(auth: Authentication, @PathVariable id: UUID) {
        auth.requireOwner()
        categories.delete(auth.organizationId(), id)
    }
}
