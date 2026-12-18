package org.stuvvion.stuvcommerce.storefront.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.storefront.domain.model.StoreKey

data class CreatedStoreKey(val key: StoreKey, val rawKey: String)

interface ManageStoreKeys {
    /** El valor en claro solo existe en esta respuesta; después únicamente queda su hash. */
    suspend fun create(organizationId: UUID, label: String, storeId: UUID? = null): CreatedStoreKey
    suspend fun list(organizationId: UUID): List<StoreKey>
    suspend fun revoke(organizationId: UUID, id: UUID)
}
