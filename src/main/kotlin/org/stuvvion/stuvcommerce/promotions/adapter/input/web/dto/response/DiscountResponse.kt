package org.stuvvion.stuvcommerce.promotions.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.promotions.domain.model.Discount

data class DiscountResponse(
    val id: UUID, val code: String, val kind: String, val percent: Int?, val amountCents: Long?, val currency: String?, val minSubtotalCents: Long, val usageLimit: Int?,
    val oncePerCustomer: Boolean, val startsAt: Instant?, val endsAt: Instant?, val active: Boolean, val used: Int, val createdAt: Instant,
)
fun Discount.toResponse() = DiscountResponse(id, code, kind.name, percent, amountCents, currency, minSubtotalCents, usageLimit, oncePerCustomer, startsAt, endsAt, active, used, createdAt)
