package org.stuvvion.stuvcommerce.stores.api

import java.util.UUID

/** Contrato para otros contextos: saber si una tienda existe, pertenece a la organización y está operativa. */
interface StoreDirectory {
    /** null si la tienda no existe o es de otra organización. */
    suspend fun find(organizationId: UUID, storeId: UUID): StoreRef?
    /** La primera tienda activa de la organización; null si no tiene. */
    suspend fun primary(organizationId: UUID): StoreRef?
}

data class StoreRef(val id: UUID, val code: String, val name: String, val active: Boolean, val defaultCurrency: String, val defaultLocale: String, val timezone: String, val displayRates: Map<String, java.math.BigDecimal> = emptyMap(),
)
