package org.stuvvion.stuvcommerce.catalog.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.domain.model.Category
import org.stuvvion.stuvcommerce.catalog.domain.model.Product
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductImage
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductOption
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductStatus

data class VariantInput(val sku: String, val priceCents: Long, val compareAtCents: Long? = null, val optionValues: List<String> = emptyList(), val imageUrl: String? = null, val active: Boolean = true)

data class ProductInput(
    val name: String, val currency: String, val variants: List<VariantInput>,
    /** Vacío: se deriva del nombre. */
    val slug: String? = null,
    val description: String = "", val brand: String? = null, val status: ProductStatus = ProductStatus.DRAFT, val vatPercent: Int? = null,
    val options: List<ProductOption> = emptyList(), val images: List<ProductImage> = emptyList(), val categoryIds: List<UUID> = emptyList(),
    val seoTitle: String? = null, val seoDescription: String? = null,
)

data class ProductSearch(val text: String? = null, val status: ProductStatus? = null, val categoryId: UUID? = null, val page: Int = 1, val limit: Int = 50)

data class Page<T>(val items: List<T>, val nextPage: Int?)

interface ManageCatalog {
    suspend fun create(organizationId: UUID, input: ProductInput): Product
    /** Sustituye la ficha completa. Las variantes se reconocen por su SKU: las que no vienen se quitan. */
    suspend fun replace(organizationId: UUID, id: UUID, input: ProductInput): Product
    suspend fun setStatus(organizationId: UUID, id: UUID, status: ProductStatus): Product
    suspend fun get(organizationId: UUID, id: UUID): Product
    suspend fun search(organizationId: UUID, search: ProductSearch): Page<Product>
}

data class CategoryInput(val name: String, val slug: String? = null, val parentId: UUID? = null, val description: String = "", val imageUrl: String? = null, val position: Int = 0)

interface ManageCategories {
    suspend fun list(organizationId: UUID): List<Category>
    suspend fun create(organizationId: UUID, input: CategoryInput): Category
    suspend fun update(organizationId: UUID, id: UUID, input: CategoryInput): Category
    /** Los productos se conservan; solo dejan de estar en la categoría. */
    suspend fun delete(organizationId: UUID, id: UUID)
}
