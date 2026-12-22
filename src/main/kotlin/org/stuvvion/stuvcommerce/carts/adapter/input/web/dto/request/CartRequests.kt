package org.stuvvion.stuvcommerce.carts.adapter.input.web.dto.request

import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.Size

/** `currency` se puede omitir si la clave es de una tienda: se usa la moneda de la tienda. */
data class OpenCartRequest(@field:Size(min = 3, max = 3) val currency: String? = null)
data class CartItemRequest(@field:Min(0) @field:Max(1000) val quantity: Int)
