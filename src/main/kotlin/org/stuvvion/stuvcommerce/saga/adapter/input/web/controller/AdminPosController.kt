package org.stuvvion.stuvcommerce.saga.adapter.input.web.controller

import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request.CheckoutLineRequest
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request.PosQuoteRequest
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request.PosSaleRequest
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.CheckoutResponse
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.QuoteResponse
import org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.saga.application.port.input.LineRequest
import org.stuvvion.stuvcommerce.saga.application.port.input.PosQuoteCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.PosSaleCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.SellAtCounter
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId

/** Punto de venta: cualquier persona de la organización puede vender. El dinero se cobra en el mostrador, no en la pasarela. */
@RestController
@RequestMapping("/api/v1/admin/pos")
class AdminPosController(private val counter: SellAtCounter) {
    @PostMapping("/quote")
    suspend fun quote(auth: Authentication, @Valid @RequestBody body: PosQuoteRequest): QuoteResponse =
        counter.quote(PosQuoteCommand(auth.organizationId(), body.lines.toDomain(), body.customerEmail, body.discountCode, body.giftCardCode)).toResponse()

    /** `Idempotency-Key` obligatoria: reintentar no repite la venta. 201 registrada, 202 en curso, 422 no se pudo (p. ej. sin existencias). */
    @PostMapping("/sales")
    suspend fun sell(auth: Authentication, @RequestHeader("Idempotency-Key") key: String, @Valid @RequestBody body: PosSaleRequest): ResponseEntity<CheckoutResponse> {
        val view = counter.sell(
            PosSaleCommand(auth.organizationId(), key.trim(), body.lines.toDomain(), body.tender, body.expectedTotalCents, body.customerEmail, body.billing?.toDomain(), body.discountCode, body.giftCardCode),
        )
        val status = when (view.status) { "COMPLETED" -> HttpStatus.CREATED; "FAILED" -> HttpStatus.UNPROCESSABLE_ENTITY; else -> HttpStatus.ACCEPTED }
        return ResponseEntity.status(status).body(view.toResponse())
    }

    private fun List<CheckoutLineRequest>.toDomain() = map { LineRequest(it.sku, it.quantity) }
}
