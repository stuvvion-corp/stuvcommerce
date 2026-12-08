package org.stuvvion.stuvcommerce.catalog.api

import java.util.UUID

/** Contrato que otros contextos pueden usar. Nada fuera de `api` es visible para ellos. */
interface CatalogApi {
    /** Precio vigente y datos congelables en un pedido; null si el SKU no existe o está inactivo. */
    suspend fun sellable(organizationId: UUID, sku: String): SellableProduct?
    suspend fun listSellable(organizationId: UUID, limit: Int, afterSku: String?): List<SellableProduct>
}

data class SellableProduct(val sku: String, val name: String, val unitCents: Long, val currency: String)
