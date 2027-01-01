package org.stuvvion.stuvcommerce.saga.adapter.input.web.controller

import jakarta.validation.Valid
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request.QuoteRequest
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.QuoteResponse
import org.stuvvion.stuvcommerce.saga.application.port.input.LineRequest
import org.stuvvion.stuvcommerce.saga.application.port.input.QuoteCommand
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request.AddressRequest
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request.CartCheckoutRequest
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request.CheckoutRequest
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.CheckoutResponse
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.saga.application.port.input.CartCheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutView
import org.stuvvion.stuvcommerce.saga.application.port.input.QueryCheckout
import org.stuvvion.stuvcommerce.saga.application.port.input.StartCheckout
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.CUSTOMER_TOKEN_HEADER
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId

/** API pública de la tienda (clave `X-Store-Key`). `Idempotency-Key` es OBLIGATORIA: reintentar con la misma clave nunca duplica el pedido ni el cobro. */
@RestController
@RequestMapping("/store/v1")
class StorefrontCheckoutController(private val start: StartCheckout, private val query: QueryCheckout) {

    @PostMapping("/checkouts")
    suspend fun checkout(auth: Authentication, @RequestHeader("Idempotency-Key") key: String, @Valid @RequestBody body: CheckoutRequest): ResponseEntity<CheckoutResponse> {
        val view = start.start(
            CheckoutCommand(
                auth.organizationId(), key.trim(), body.customerEmail.trim().lowercase(), body.currency.uppercase(),
                body.lines.map { LineRequest(it.sku.trim().uppercase(), it.quantity) },
                body.address.toDomain(), body.paymentToken.ifEmpty { body.returnUrl }, body.shippingRateId, body.discountCode, body.billing?.toDomain(), body.giftCardCode,
            ),
        )
        return respond(view)
    }

    /** Paga un carrito. Mientras la compra está en curso el carrito no se edita ni admite otro pago; si falla, vuelve a quedar abierto. */
    @PostMapping("/carts/{cartId}/checkout")
    suspend fun checkoutCart(
        auth: Authentication, @RequestHeader("Idempotency-Key") key: String, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?,
        @PathVariable cartId: UUID, @Valid @RequestBody body: CartCheckoutRequest,
    ): ResponseEntity<CheckoutResponse> = respond(
        start.startFromCart(
            CartCheckoutCommand(auth.organizationId(), key.trim(), cartId, token, body.customerEmail, body.address?.toDomain(), body.savedAddressId, body.paymentToken.ifEmpty { body.returnUrl }, body.expectedTotalCents, body.shippingRateId, body.discountCode, body.billing?.toDomain(), body.giftCardCode, body.onAccount),
        ),
    )

    /** Total de un carrito con su envío y su código de descuento. No reserva ni gasta nada: se puede pedir en cada cambio del formulario. */
    @PostMapping("/carts/{cartId}/quote")
    suspend fun quote(
        auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?, @PathVariable cartId: UUID, @Valid @RequestBody(required = false) body: QuoteRequest?,
    ): QuoteResponse = query.quote(QuoteCommand(auth.organizationId(), cartId, token, body?.customerEmail, body?.country, body?.city, body?.shippingRateId, body?.discountCode, body?.giftCardCode)).toResponse()

    @GetMapping("/checkouts/{id}")
    suspend fun get(auth: Authentication, @PathVariable id: UUID): CheckoutResponse = query.get(auth.organizationId(), id).toResponse()

    /** 201 si terminó bien; 202 si sigue en curso (consultar GET) o está en revisión; 422 si falló y se revirtió. */
    private fun respond(view: CheckoutView): ResponseEntity<CheckoutResponse> {
        val status = when (view.status) { "COMPLETED" -> HttpStatus.CREATED; "FAILED" -> HttpStatus.UNPROCESSABLE_ENTITY; else -> HttpStatus.ACCEPTED }
        return ResponseEntity.status(status).body(view.toResponse())
    }

    private fun AddressRequest.toDomain() = SagaAddress(recipient.trim(), line1.trim(), city.trim(), postalCode.trim(), country.uppercase())
}
