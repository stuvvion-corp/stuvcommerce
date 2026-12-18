package org.stuvvion.stuvcommerce.stores.adapter.input.web.controller

import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.storeId
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.stores.adapter.input.web.dto.response.StorefrontStoreResponse
import org.stuvvion.stuvcommerce.stores.adapter.input.web.dto.response.toStorefrontResponse
import org.stuvvion.stuvcommerce.stores.api.StoreDirectory

/** Configuración pública de la tienda de la clave (`X-Store-Key`). Solo para claves vinculadas a una tienda. */
@RestController
@RequestMapping("/store/v1/store")
class StorefrontStoreController(private val stores: StoreDirectory) {
    @GetMapping
    suspend fun current(auth: Authentication): StorefrontStoreResponse {
        val id = auth.storeId() ?: throw NotFoundException("this store key is not bound to a store")
        return stores.find(auth.organizationId(), id)?.takeIf { it.active }?.toStorefrontResponse() ?: throw NotFoundException("store not found")
    }
}
