package org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.request

import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.application.port.input.CategoryInput
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductInput
import org.stuvvion.stuvcommerce.catalog.application.port.input.VariantInput
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductImage
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductOption
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductStatus

/** `optionValues`: un valor por cada opción del producto, en el mismo orden. `compareAtCents`: precio anterior, mayor que `priceCents`. */
data class VariantRequest(val sku: String, val priceCents: Long, val compareAtCents: Long? = null, val optionValues: List<String> = emptyList(), val imageUrl: String? = null, val active: Boolean = true)
data class ProductOptionRequest(val name: String, val values: List<String>)
data class ProductImageRequest(val url: String, val alt: String? = null)

/** Ficha completa. Sin `slug` se deriva del nombre (al crear) o se conserva (al editar). `description` admite Markdown. */
data class ProductRequest(
    val name: String, val currency: String, val variants: List<VariantRequest>, val slug: String? = null, val description: String = "", val brand: String? = null,
    /** IVA del producto: 0, 5 o 15; ausente = el de la tienda. */
    val vatPercent: Int? = null,
    val status: ProductStatus = ProductStatus.DRAFT, val options: List<ProductOptionRequest> = emptyList(), val images: List<ProductImageRequest> = emptyList(),
    val categoryIds: List<UUID> = emptyList(), val seoTitle: String? = null, val seoDescription: String? = null,
) {
    fun toInput() = ProductInput(
        name, currency, variants.map { VariantInput(it.sku, it.priceCents, it.compareAtCents, it.optionValues, it.imageUrl, it.active) }, slug, description, brand, status, vatPercent,
        options.map { ProductOption(it.name, it.values) }, images.map { ProductImage(it.url, it.alt) }, categoryIds, seoTitle, seoDescription,
    )
}
data class ProductStatusRequest(val status: ProductStatus)

data class CategoryRequest(val name: String, val slug: String? = null, val parentId: UUID? = null, val description: String = "", val imageUrl: String? = null, val position: Int = 0) {
    fun toInput() = CategoryInput(name, slug, parentId, description, imageUrl, position)
}
