package org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.application.port.input.Page
import org.stuvvion.stuvcommerce.catalog.application.port.input.StoreProduct
import org.stuvvion.stuvcommerce.catalog.domain.model.Category
import org.stuvvion.stuvcommerce.catalog.domain.model.Product
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductImage
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductOption

data class ProductImageResponse(val url: String, val alt: String?)
data class ProductOptionResponse(val name: String, val values: List<String>)
data class VariantResponse(val sku: String, val title: String, val priceCents: Long, val compareAtCents: Long?, val optionValues: List<String>, val imageUrl: String?, val active: Boolean)
data class ProductResponse(
    val id: UUID, val slug: String, val name: String, val description: String, val brand: String?, val status: String, val currency: String,
    val options: List<ProductOptionResponse>, val variants: List<VariantResponse>, val images: List<ProductImageResponse>, val categoryIds: List<UUID>,
    val seoTitle: String?, val seoDescription: String?, val createdAt: Instant, val updatedAt: Instant,
    val vatPercent: Int?,
)
data class ProductPageResponse(val items: List<ProductResponse>, val nextPage: Int?)

/** Producto en un listado de la tienda. `priceCents` es el precio más bajo y `maxPriceCents` el más alto de sus variantes. */
data class StoreProductResponse(
    val id: UUID, val slug: String, val name: String, val brand: String?, val currency: String, val priceCents: Long, val maxPriceCents: Long, val compareAtCents: Long?,
    val image: ProductImageResponse?, val variantCount: Int, val available: Boolean,
    /** Solo si tiene una única variante: se puede añadir al carrito sin elegir nada. */
    val sku: String?,
)
data class StoreProductPageResponse(val items: List<StoreProductResponse>, val nextPage: Int?)
/** `available`: unidades libres, como mucho 10: no se publican las existencias reales. */
data class StoreVariantResponse(val sku: String, val title: String, val priceCents: Long, val compareAtCents: Long?, val optionValues: List<String>, val imageUrl: String?, val available: Long)
data class StoreProductDetailResponse(
    val id: UUID, val slug: String, val name: String, val description: String, val brand: String?, val currency: String, val options: List<ProductOptionResponse>,
    val variants: List<StoreVariantResponse>, val images: List<ProductImageResponse>, val categoryIds: List<UUID>, val seoTitle: String?, val seoDescription: String?, val updatedAt: Instant,
)
data class CategoryResponse(val id: UUID, val parentId: UUID?, val slug: String, val name: String, val description: String, val imageUrl: String?, val position: Int)

private fun ProductImage.toResponse() = ProductImageResponse(url, alt)
private fun ProductOption.toResponse() = ProductOptionResponse(name, values)

fun Product.toResponse() = ProductResponse(
    id, slug, name, description, brand, status.name, currency.code, options.map { it.toResponse() },
    variants.map { VariantResponse(it.sku, it.title, it.price.value, it.compareAt?.value, it.optionValues, it.imageUrl, it.active) },
    images.map { it.toResponse() }, categoryIds, seoTitle, seoDescription, createdAt, updatedAt, vatPercent,
)
fun Page<Product>.toResponse() = ProductPageResponse(items.map { it.toResponse() }, nextPage)

fun StoreProduct.toSummary(): StoreProductResponse {
    val variants = product.onSale
    val cheapest = variants.minBy { it.price.value }
    return StoreProductResponse(
        product.id, product.slug, product.name, product.brand, product.currency.code, cheapest.price.value, variants.maxOf { it.price.value }, cheapest.compareAt?.value,
        product.images.firstOrNull()?.toResponse(), variants.size, available.values.any { it > 0 }, variants.singleOrNull()?.sku,
    )
}
fun Page<StoreProduct>.toStoreResponse() = StoreProductPageResponse(items.map { it.toSummary() }, nextPage)
fun StoreProduct.toDetail() = StoreProductDetailResponse(
    product.id, product.slug, product.name, product.description, product.brand, product.currency.code, product.options.map { it.toResponse() },
    product.onSale.map { StoreVariantResponse(it.sku, it.title, it.price.value, it.compareAt?.value, it.optionValues, it.imageUrl, (available[it.sku] ?: 0).coerceIn(0, 10)) },
    product.images.map { it.toResponse() }, product.categoryIds, product.seoTitle, product.seoDescription, product.updatedAt,
)
fun Category.toResponse() = CategoryResponse(id, parentId, slug, name, description, imageUrl, position)
