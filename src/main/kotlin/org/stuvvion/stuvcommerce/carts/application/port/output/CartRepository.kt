package org.stuvvion.stuvcommerce.carts.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.carts.domain.model.Cart

interface CartRepository {
    /** false si el comprador ya tiene otro carrito abierto en esa tienda y moneda. */
    suspend fun insert(cart: Cart, now: Instant): Boolean
    suspend fun find(org: UUID, id: UUID): Cart?
    /** Como [find], pero bloquea la fila hasta el fin de la transacción. */
    suspend fun lock(org: UUID, id: UUID): Cart?
    suspend fun findOpen(org: UUID, customerId: UUID, storeId: UUID?, currency: String): Cart?
    suspend fun putItem(cartId: UUID, sku: String, quantity: Int, now: Instant)
    suspend fun removeItem(cartId: UUID, sku: String)
    suspend fun assign(org: UUID, id: UUID, customerId: UUID, now: Instant)
    suspend fun markMerged(org: UUID, id: UUID, now: Instant)
    suspend fun touch(org: UUID, id: UUID, now: Instant)
    suspend fun markCheckout(org: UUID, id: UUID, checkoutId: UUID, now: Instant)
    suspend fun findByCheckout(org: UUID, checkoutId: UUID): Cart?
    suspend fun reopen(org: UUID, checkoutId: UUID, now: Instant)
    suspend fun convert(org: UUID, checkoutId: UUID, now: Instant)
}
