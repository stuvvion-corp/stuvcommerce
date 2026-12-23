package org.stuvvion.stuvcommerce.catalog.adapter.input.web.controller

import java.util.UUID
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.CategoryResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.StoreProductDetailResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.StoreProductPageResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.toDetail
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.toStoreResponse
import org.stuvvion.stuvcommerce.catalog.application.port.input.BrowseCatalog
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductSort
import org.stuvvion.stuvcommerce.catalog.application.port.input.StoreSearch
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId

/** Catálogo público (clave de tienda): solo productos y variantes a la venta. */
@RestController
@RequestMapping("/store/v1")
class StorefrontCatalogController(private val catalog: BrowseCatalog) {

    /** `category` incluye sus subcategorías. Con `ids` devuelve solo esos productos, en ese orden y sin paginar (máximo 50). */
    @GetMapping("/products")
    suspend fun list(
        auth: Authentication, @RequestParam(required = false) query: String?, @RequestParam(required = false) category: String?, @RequestParam(required = false) ids: List<UUID>?,
        @RequestParam(defaultValue = "NEWEST") sort: ProductSort, @RequestParam(defaultValue = "1") page: Int, @RequestParam(defaultValue = "24") limit: Int,
    ): StoreProductPageResponse = catalog.products(auth.organizationId(), StoreSearch(query, category?.ifBlank { null }, ids.orEmpty(), sort, page, limit)).toStoreResponse()

    @GetMapping("/products/{slug}")
    suspend fun get(auth: Authentication, @PathVariable slug: String): StoreProductDetailResponse = catalog.product(auth.organizationId(), slug).toDetail()

    /** Todas las categorías; el árbol se arma con `parentId`. */
    @GetMapping("/categories")
    suspend fun categories(auth: Authentication): List<CategoryResponse> = catalog.categories(auth.organizationId()).map { it.toResponse() }
}
