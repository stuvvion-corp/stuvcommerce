package org.stuvvion.stuvcommerce.catalog.adapter.input.web.controller

import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.StoreProductPageResponse
import org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response.toStoreResponse
import org.stuvvion.stuvcommerce.catalog.api.CatalogApi
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId

/** Catálogo público (clave de tienda): solo productos activos. */
@RestController
@RequestMapping("/store/v1/products")
class StorefrontCatalogController(private val catalog: CatalogApi) {
    @GetMapping
    suspend fun list(auth: Authentication, @RequestParam(defaultValue = "50") limit: Int, @RequestParam(required = false) after: String?): StoreProductPageResponse {
        val n = limit.coerceIn(1, 100)
        val items = catalog.listSellable(auth.organizationId(), n, after)
        return StoreProductPageResponse(items.map { it.toStoreResponse() }, if (items.size == n) items.last().sku else null)
    }
}
