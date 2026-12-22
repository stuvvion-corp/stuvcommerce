package org.stuvvion.stuvcommerce.carts.adapter.input.web.controller

import jakarta.validation.Valid
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.carts.adapter.input.web.dto.request.CartItemRequest
import org.stuvvion.stuvcommerce.carts.adapter.input.web.dto.request.OpenCartRequest
import org.stuvvion.stuvcommerce.carts.adapter.input.web.dto.response.CartResponse
import org.stuvvion.stuvcommerce.carts.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.carts.application.port.input.ManageCart
import org.stuvvion.stuvcommerce.carts.application.port.input.Shopper
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.CUSTOMER_TOKEN_HEADER
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.storeId

/** Carrito de la tienda. Pagar: `POST /store/v1/carts/{id}/checkout`. */
@RestController
@RequestMapping("/store/v1/carts")
class StorefrontCartController(private val carts: ManageCart) {

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    suspend fun open(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @Valid @RequestBody(required = false) body: OpenCartRequest?): CartResponse =
        carts.open(auth.shopper(token), body?.currency).toResponse()

    @GetMapping("/{id}")
    suspend fun get(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @PathVariable id: UUID): CartResponse =
        carts.get(auth.shopper(token), id).toResponse()

    /** Fija la cantidad de un producto. Es idempotente; `quantity: 0` lo quita. */
    @PutMapping("/{id}/items/{sku}")
    suspend fun put(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @PathVariable id: UUID, @PathVariable sku: String, @Valid @RequestBody body: CartItemRequest): CartResponse =
        carts.setQuantity(auth.shopper(token), id, sku, body.quantity).toResponse()

    @DeleteMapping("/{id}/items/{sku}")
    suspend fun remove(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @PathVariable id: UUID, @PathVariable sku: String): CartResponse =
        carts.setQuantity(auth.shopper(token), id, sku, 0).toResponse()

    /** Tras iniciar sesión: el carrito anónimo pasa al comprador (o se suma al que ya tenía). */
    @PostMapping("/{id}/claim")
    suspend fun claim(auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @PathVariable id: UUID): CartResponse =
        carts.claim(auth.shopper(token), id).toResponse()

    private fun Authentication.shopper(token: String?) = Shopper(organizationId(), storeId(), token)
}
