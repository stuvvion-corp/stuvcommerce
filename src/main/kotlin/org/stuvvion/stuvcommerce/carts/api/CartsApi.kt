package org.stuvvion.stuvcommerce.carts.api

import java.util.UUID

data class CartLineSnapshot(val sku: String, val quantity: Int, val name: String, val unitCents: Long, val vatPercent: Int? = null)
data class CartSnapshot(val currency: String, val lines: List<CartLineSnapshot>)

/** Ciclo de compra del carrito. Todas las operaciones son idempotentes por `checkoutId`. */
interface CartsApi {
    /** Contenido con precios vigentes, sin bloquear nada. Falla si está vacío o alguna línea no se puede comprar. */
    suspend fun snapshot(organizationId: UUID, cartId: UUID, customerId: UUID?): CartSnapshot
    /**
     * Bloquea el carrito para ESTE checkout y devuelve su contenido con precios vigentes. Debe llamarse dentro de la transacción que crea el checkout.
     * Un carrito solo puede tener una compra en curso: con otro `checkoutId` responde conflicto, así dos pestañas no pagan dos veces lo mismo.
     */
    suspend fun beginCheckout(organizationId: UUID, cartId: UUID, customerId: UUID?, checkoutId: UUID): CartSnapshot
    /** El checkout falló y se revirtió: el carrito vuelve a poder editarse y pagarse. */
    suspend fun reopen(organizationId: UUID, checkoutId: UUID)
    /** Compra terminada: el carrito queda cerrado. */
    suspend fun convert(organizationId: UUID, checkoutId: UUID)
}
