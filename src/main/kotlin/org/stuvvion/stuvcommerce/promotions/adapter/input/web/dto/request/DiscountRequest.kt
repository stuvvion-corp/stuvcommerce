package org.stuvvion.stuvcommerce.promotions.adapter.input.web.dto.request

import java.time.Instant
import org.stuvvion.stuvcommerce.promotions.application.port.input.DiscountInput
import org.stuvvion.stuvcommerce.promotions.domain.model.DiscountKind

/** `PERCENT` usa `percent`; `FIXED`, `amountCents` y `currency`; `FREE_SHIPPING`, ninguno. Con `minSubtotalCents` también hace falta `currency`. */
data class DiscountRequest(
    val code: String, val kind: DiscountKind, val percent: Int? = null, val amountCents: Long? = null, val currency: String? = null, val minSubtotalCents: Long = 0,
    val usageLimit: Int? = null, val oncePerCustomer: Boolean = false, val startsAt: Instant? = null, val endsAt: Instant? = null, val active: Boolean = true,
) {
    fun toInput() = DiscountInput(code, kind, percent, amountCents, currency, minSubtotalCents, usageLimit, oncePerCustomer, startsAt, endsAt, active)
}
