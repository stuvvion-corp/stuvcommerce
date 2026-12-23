package org.stuvvion.stuvcommerce.carts.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.carts.domain.model.PricedCart

/** `issue`: null, UNAVAILABLE, CURRENCY_MISMATCH o INSUFFICIENT_STOCK. */
data class CartLineResponse(val sku: String, val name: String?, val slug: String?, val imageUrl: String?, val quantity: Int, val unitCents: Long, val lineCents: Long, val issue: String?)
data class CartResponse(
    val id: UUID, val status: String, val currency: String, val lines: List<CartLineResponse>, val itemCount: Int, val subtotalCents: Long, val readyForCheckout: Boolean, val updatedAt: Instant,
)

fun PricedCart.toResponse() = CartResponse(
    cart.id, cart.status.name, cart.currency, lines.map { CartLineResponse(it.sku, it.product?.name, it.product?.slug, it.product?.imageUrl, it.quantity, it.unitCents, it.lineCents, it.issue?.name) },
    lines.sumOf { it.quantity }, subtotalCents, readyForCheckout, cart.updatedAt,
)
