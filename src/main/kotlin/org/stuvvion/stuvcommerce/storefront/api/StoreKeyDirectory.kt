package org.stuvvion.stuvcommerce.storefront.api

import java.util.UUID

interface StoreKeyDirectory {
    /** Organización (y tienda, si la clave está vinculada) de la clave en claro; null si no existe, está revocada o su tienda está desactivada. */
    suspend fun resolve(rawKey: String): ResolvedStoreKey?
}

data class ResolvedStoreKey(val organizationId: UUID, val storeId: UUID?)
