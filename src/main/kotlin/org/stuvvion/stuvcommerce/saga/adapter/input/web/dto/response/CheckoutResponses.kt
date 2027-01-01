package org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutQuote
import org.stuvvion.stuvcommerce.shipping.api.ShippingOption
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutView
import org.stuvvion.stuvcommerce.saga.application.port.output.StepLogEntry

data class CheckoutResponse(val id: UUID, val status: String, val failureReason: String?, val orderId: UUID?, val totalCents: Long?, val currency: String?, val paymentUrl: String? = null)
data class StepLogResponse(val step: String, val direction: String, val outcome: String, val detail: String?, val at: Instant)

fun CheckoutView.toResponse() = CheckoutResponse(id, status, failureReason, orderId, totalCents, currency, paymentUrl)
fun StepLogEntry.toResponse() = StepLogResponse(step, direction, outcome, detail, at)

data class ShippingOptionResponse(val id: UUID, val name: String, val priceCents: Long, val minDays: Int?, val maxDays: Int?)
/** `discountIssue`: por qué no se aplicó el código. `shippingRequired`: hay que elegir una de `shippingOptions` para pagar. `totalCents` ya incluye el envío elegido. */
data class QuoteResponse(
    val currency: String, val subtotalCents: Long, val discountCents: Long, val discountCode: String?, val discountIssue: String?, val shippingRequired: Boolean,
    val shippingOptions: List<ShippingOptionResponse>, val shipping: ShippingOptionResponse?, val totalCents: Long,
    /** La tienda emite factura; `billingRequired`: hay que enviar `billing` al pagar. */
    val invoiceOffered: Boolean, val billingRequired: Boolean,
    /** Con `giftCardCode`: `giftCardCents` lo paga la tarjeta y `amountDueCents` se cobra con el otro medio. */
    val giftCardCents: Long, val giftCardIssue: String?, val amountDueCents: Long,
    /** Cliente de empresa: descuento aplicado, cupo de crédito disponible (null = no compra a crédito) y plazo. */
    val tradeDiscountPercent: Int, val creditAvailableCents: Long?, val creditDays: Int,
)
private fun ShippingOption.toResponse() = ShippingOptionResponse(id, name, priceCents, minDays, maxDays)
fun CheckoutQuote.toResponse() = QuoteResponse(currency, subtotalCents, discountCents, discountCode, discountIssue?.name, shippingRequired, shippingOptions.map { it.toResponse() }, shipping?.toResponse(), totalCents, invoiceOffered, billingRequired, giftCardCents, giftCardIssue?.name, amountDueCents, tradeDiscountPercent, creditAvailableCents, creditDays)
