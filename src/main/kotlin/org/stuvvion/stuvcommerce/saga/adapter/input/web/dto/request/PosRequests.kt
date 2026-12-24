package org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.request

import jakarta.validation.Valid
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size
import org.stuvvion.stuvcommerce.shared.domain.Tender

/** `expectedTotalCents` es el total que se le dijo al cliente; `tender` es cómo pagó lo que no cubre la tarjeta regalo. */
data class PosSaleRequest(
    @field:NotEmpty @field:Size(max = 50) @field:Valid val lines: List<CheckoutLineRequest>,
    val tender: Tender,
    @field:Min(0) val expectedTotalCents: Long,
    @field:Size(max = 254) val customerEmail: String? = null,
    @field:Valid val billing: BillingRequest? = null,
    @field:Size(max = 40) val discountCode: String? = null,
    @field:Size(max = 40) val giftCardCode: String? = null,
)

data class PosQuoteRequest(
    @field:NotEmpty @field:Size(max = 50) @field:Valid val lines: List<CheckoutLineRequest>,
    @field:Size(max = 254) val customerEmail: String? = null,
    @field:Size(max = 40) val discountCode: String? = null,
    @field:Size(max = 40) val giftCardCode: String? = null,
)
