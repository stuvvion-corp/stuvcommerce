package org.stuvvion.stuvcommerce.stores.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.stores.api.StoreRef
import org.stuvvion.stuvcommerce.stores.domain.model.Store

data class StoreResponse(
    val id: UUID, val code: String, val name: String, val status: String, val defaultCurrency: String, val defaultLocale: String, val timezone: String,
    val createdAt: Instant, val updatedAt: Instant,
)
/** Vista pública de la tienda para el storefront: sin fechas internas ni estado administrativo. */
data class StorefrontStoreResponse(val code: String, val name: String, val currency: String, val locale: String, val timezone: String)

fun Store.toResponse() = StoreResponse(id, code, name, status.name, defaultCurrency.code, defaultLocale, timezone, createdAt, updatedAt)
fun StoreRef.toStorefrontResponse() = StorefrontStoreResponse(code, name, defaultCurrency, defaultLocale, timezone)
