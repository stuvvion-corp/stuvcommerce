package org.stuvvion.stuvcommerce.carts.domain.model

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.api.SellableProduct

enum class CartStatus { OPEN, CHECKOUT, CONVERTED, MERGED }

data class CartItem(val sku: String, val quantity: Int)

data class Cart(
    val id: UUID, val organizationId: UUID, val storeId: UUID?, val customerId: UUID?, val currency: String,
    val status: CartStatus, val checkoutId: UUID?, val items: List<CartItem>, val updatedAt: Instant,
)

/** Por qué una línea impide pagar. */
enum class CartLineIssue { UNAVAILABLE, CURRENCY_MISMATCH, INSUFFICIENT_STOCK }

/** Línea con el precio de catálogo de AHORA: el carrito no guarda precios. */
data class PricedCartLine(val sku: String, val product: SellableProduct?, val quantity: Int, val unitCents: Long, val issue: CartLineIssue?) {
    val lineCents: Long get() = Math.multiplyExact(unitCents, quantity.toLong())
}

data class PricedCart(val cart: Cart, val lines: List<PricedCartLine>) {
    val subtotalCents: Long get() = lines.fold(0L) { acc, l -> Math.addExact(acc, l.lineCents) }
    val readyForCheckout: Boolean get() = cart.status == CartStatus.OPEN && lines.isNotEmpty() && lines.all { it.issue == null }
}
