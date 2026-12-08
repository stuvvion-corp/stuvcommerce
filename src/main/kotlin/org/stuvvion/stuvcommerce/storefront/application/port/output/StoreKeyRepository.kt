package org.stuvvion.stuvcommerce.storefront.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.storefront.domain.model.StoreKey

interface StoreKeyRepository {
    suspend fun insert(k: StoreKey)
    suspend fun findActiveByHash(hash: String): StoreKey?
    suspend fun list(org: UUID): List<StoreKey>
    suspend fun revoke(org: UUID, id: UUID, at: Instant): Boolean
}
