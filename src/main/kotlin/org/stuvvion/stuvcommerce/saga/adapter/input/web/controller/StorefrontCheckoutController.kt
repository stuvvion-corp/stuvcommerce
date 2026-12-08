package org.stuvvion.stuvcommerce.saga.adapter.input.web.controller

import jakarta.validation.Valid
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request.CheckoutRequest
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.CheckoutResponse
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.QueryCheckout
import org.stuvvion.stuvcommerce.saga.application.port.input.StartCheckout
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.saga.domain.model.SagaLine
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId

/** API pública de la tienda (clave `X-Store-Key`). `Idempotency-Key` es OBLIGATORIA: reintentar con la misma clave nunca duplica el pedido ni el cobro. */
@RestController
@RequestMapping("/store/v1/checkouts")
class StorefrontCheckoutController(private val start: StartCheckout, private val query: QueryCheckout) {

    @PostMapping
    suspend fun checkout(auth: Authentication, @RequestHeader("Idempotency-Key") key: String, @Valid @RequestBody body: CheckoutRequest): ResponseEntity<CheckoutResponse> {
        val view = start.start(
            CheckoutCommand(
                auth.organizationId(), key.trim(), body.customerEmail.trim().lowercase(), body.currency.uppercase(),
                body.lines.map { SagaLine(it.sku.trim().uppercase(), it.quantity) },
                SagaAddress(body.address.recipient.trim(), body.address.line1.trim(), body.address.city.trim(), body.address.postalCode.trim(), body.address.country.uppercase()),
                body.paymentToken,
            ),
        )
        // 201 si terminó bien; 202 si sigue en curso (consultar GET); 422 si falló y se revirtió; 202 si está en revisión.
        val status = when (view.status) { "COMPLETED" -> HttpStatus.CREATED; "FAILED" -> HttpStatus.UNPROCESSABLE_ENTITY; else -> HttpStatus.ACCEPTED }
        return ResponseEntity.status(status).body(view.toResponse())
    }

    @GetMapping("/{id}")
    suspend fun get(auth: Authentication, @PathVariable id: UUID): CheckoutResponse = query.get(auth.organizationId(), id).toResponse()
}
