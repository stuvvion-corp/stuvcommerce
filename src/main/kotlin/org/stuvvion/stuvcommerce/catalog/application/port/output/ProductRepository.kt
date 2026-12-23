package org.stuvvion.stuvcommerce.catalog.application.port.output

import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductSort
import org.stuvvion.stuvcommerce.catalog.domain.model.Category
import org.stuvvion.stuvcommerce.catalog.domain.model.Product
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductStatus
import org.stuvvion.stuvcommerce.catalog.domain.model.Variant

/** El slug o un SKU ya los usa otro producto de la organización: la unicidad la garantiza la BD. */
class CatalogDuplicate(val field: String) : RuntimeException(null, null, false, false)

data class ProductFilter(
    /** Ya normalizado (sin tildes ni mayúsculas). */
    val text: String? = null,
    val status: ProductStatus? = null,
    /** null = cualquiera; vacío = ninguna. */
    val categoryIds: Set<UUID>? = null,
    val ids: List<UUID>? = null,
    /** Solo productos con alguna variante a la venta. */
    val onSaleOnly: Boolean = false,
    val sort: ProductSort = ProductSort.NEWEST,
)

data class SkuMatch(val product: Product, val variant: Variant)

interface ProductRepository {
    /** Ambas escriben la ficha, sus variantes y sus categorías; deben llamarse dentro de una transacción. Lanzan [CatalogDuplicate]. */
    suspend fun insert(p: Product, searchText: String)
    suspend fun update(p: Product, searchText: String)
    suspend fun find(organizationId: UUID, id: UUID): Product?
    suspend fun findBySlug(organizationId: UUID, slug: String): Product?
    suspend fun findBySku(organizationId: UUID, sku: String): SkuMatch?
    suspend fun slugTaken(organizationId: UUID, slug: String): Boolean
    suspend fun list(organizationId: UUID, filter: ProductFilter, limit: Int, offset: Long): List<Product>
    /** Productos que cuentan para el límite del plan: todos menos los archivados. */
    suspend fun countInPlan(organizationId: UUID): Long
}

interface CategoryRepository {
    suspend fun list(organizationId: UUID): List<Category>
    /** Lanzan [CatalogDuplicate] si el slug ya existe. */
    suspend fun insert(c: Category)
    suspend fun update(c: Category)
    suspend fun delete(organizationId: UUID, id: UUID): Boolean
}
