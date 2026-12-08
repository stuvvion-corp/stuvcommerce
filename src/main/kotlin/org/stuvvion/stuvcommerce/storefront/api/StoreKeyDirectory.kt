package org.stuvvion.stuvcommerce.storefront.api

import java.util.UUID

interface StoreKeyDirectory {
    /** Organización dueña de la clave en claro, o null si no existe o está revocada. */
    suspend fun resolve(rawKey: String): UUID?
}
