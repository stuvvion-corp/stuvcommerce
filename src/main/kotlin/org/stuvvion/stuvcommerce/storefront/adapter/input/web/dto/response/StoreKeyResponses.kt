package org.stuvvion.stuvcommerce.storefront.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.storefront.domain.model.StoreKey

data class StoreKeyResponse(val id: UUID, val label: String, val storeId: UUID?, val createdAt: Instant, val revokedAt: Instant?)
/** `key` aparece UNA sola vez (al crearla). */
data class CreatedStoreKeyResponse(val id: UUID, val label: String, val storeId: UUID?, val key: String)

fun StoreKey.toResponse() = StoreKeyResponse(id, label, storeId, createdAt, revokedAt)
