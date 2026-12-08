package org.stuvvion.stuvcommerce.catalog.adapter.input.web.dto.response

import org.stuvvion.stuvcommerce.catalog.api.SellableProduct
import org.stuvvion.stuvcommerce.catalog.domain.model.Product

data class ProductResponse(val sku: String, val name: String, val priceCents: Long, val currency: String, val active: Boolean)
data class ProductPageResponse(val items: List<ProductResponse>, val nextAfter: String?)
data class StoreProductResponse(val sku: String, val name: String, val priceCents: Long, val currency: String)
data class StoreProductPageResponse(val items: List<StoreProductResponse>, val nextAfter: String?)

fun Product.toResponse() = ProductResponse(sku, name, price.value, currency.code, active)
fun SellableProduct.toStoreResponse() = StoreProductResponse(sku, name, unitCents, currency)
