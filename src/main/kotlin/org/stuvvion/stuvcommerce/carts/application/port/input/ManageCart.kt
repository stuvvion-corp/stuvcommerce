package org.stuvvion.stuvcommerce.carts.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.carts.domain.model.PricedCart

/** Quién pide: organización y tienda de la clave, y el comprador si inició sesión. */
data class Shopper(val organizationId: UUID, val storeId: UUID?, val customerToken: String?)

interface ManageCart {
    /** Con sesión devuelve el carrito abierto del comprador si ya tiene uno. `currency` es opcional si la clave es de una tienda. */
    suspend fun open(shopper: Shopper, currency: String?): PricedCart
    suspend fun get(shopper: Shopper, cartId: UUID): PricedCart
    /** Fija la cantidad (no la suma): repetir la petición no cambia el resultado. 0 quita la línea. */
    suspend fun setQuantity(shopper: Shopper, cartId: UUID, sku: String, quantity: Int): PricedCart
    /** Pasa un carrito anónimo al comprador que acaba de iniciar sesión; si ya tenía uno abierto, suma las líneas en ese. */
    suspend fun claim(shopper: Shopper, cartId: UUID): PricedCart
}
