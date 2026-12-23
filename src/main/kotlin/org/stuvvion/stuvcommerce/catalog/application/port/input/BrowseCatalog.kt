package org.stuvvion.stuvcommerce.catalog.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.domain.model.Category
import org.stuvvion.stuvcommerce.catalog.domain.model.Product

enum class ProductSort { NEWEST, NAME, PRICE_ASC, PRICE_DESC }

/** [ids]: solo esos productos, en ese orden (para mostrar una selección hecha en otro sistema). Con ids no se pagina. */
data class StoreSearch(val text: String? = null, val categorySlug: String? = null, val ids: List<UUID> = emptyList(), val sort: ProductSort = ProductSort.NEWEST, val page: Int = 1, val limit: Int = 24)

/** Producto a la venta con las unidades libres de cada SKU. */
data class StoreProduct(val product: Product, val available: Map<String, Long>)

/** Lo que ve un comprador: solo productos y variantes activos. */
interface BrowseCatalog {
    suspend fun products(organizationId: UUID, search: StoreSearch): Page<StoreProduct>
    suspend fun product(organizationId: UUID, slug: String): StoreProduct
    suspend fun categories(organizationId: UUID): List<Category>
}
