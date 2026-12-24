package org.stuvvion.stuvcommerce.catalog.api

import java.util.UUID

/** Contrato que otros contextos pueden usar. Nada fuera de `api` es visible para ellos. */
interface CatalogApi {
    /** Precio vigente y datos congelables en un pedido; null si el SKU no existe o no está a la venta. */
    suspend fun sellable(organizationId: UUID, sku: String): SellableProduct?
}

/** `name` incluye la variante ("Camiseta · M / Rojo"). */
data class SellableProduct(val sku: String, val name: String, val unitCents: Long, val currency: String, val slug: String? = null, val imageUrl: String? = null, val vatPercent: Int? = null)
