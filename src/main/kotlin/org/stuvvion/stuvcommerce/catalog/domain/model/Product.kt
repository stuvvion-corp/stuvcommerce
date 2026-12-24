package org.stuvvion.stuvcommerce.catalog.domain.model

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.Cents
import org.stuvvion.stuvcommerce.shared.domain.Currency

enum class ProductStatus { DRAFT, ACTIVE, ARCHIVED }

data class ProductImage(val url: String, val alt: String?)

/** Eje de variación (Talla, Color…). El orden de los valores es el que ve el comprador. */
data class ProductOption(val name: String, val values: List<String>)

/** Lo que se vende: un SKU con su precio. Un producto sin opciones tiene una sola variante. */
data class Variant(
    val sku: String,
    val price: Cents,
    /** Precio anterior, tachado en la tienda. Siempre mayor que `price`. */
    val compareAt: Cents?,
    /** Un valor por cada opción del producto, en el mismo orden. */
    val optionValues: List<String>,
    val imageUrl: String?,
    val active: Boolean,
) {
    val title: String get() = optionValues.joinToString(" / ")
}

data class Product(
    val id: UUID,
    val organizationId: UUID,
    val slug: String,
    val name: String,
    val description: String,
    val brand: String?,
    val status: ProductStatus,
    val currency: Currency,
    val options: List<ProductOption>,
    val variants: List<Variant>,
    val images: List<ProductImage>,
    val categoryIds: List<UUID>,
    val seoTitle: String?,
    val seoDescription: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** IVA propio (0, 5 o 15); null = el de la tienda. */
    val vatPercent: Int? = null,
) {
    /** Lo que ve un comprador. */
    val onSale: List<Variant> get() = if (status == ProductStatus.ACTIVE) variants.filter { it.active } else emptyList()
}
