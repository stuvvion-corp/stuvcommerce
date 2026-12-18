package org.stuvvion.stuvcommerce.storefront.domain.model

import java.time.Instant
import java.util.UUID

/** `storeId` null = clave de organización (anterior a multi-store); si no, la clave solo da acceso a esa tienda. */
data class StoreKey(
    val id: UUID, val organizationId: UUID, val label: String, val keyHash: String, val createdAt: Instant, val revokedAt: Instant?, val storeId: UUID? = null,
)
