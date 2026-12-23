package org.stuvvion.stuvcommerce.promotions.domain.model

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.promotions.api.DiscountIssue

enum class DiscountKind { PERCENT, FIXED, FREE_SHIPPING }

data class Discount(
    val id: UUID, val organizationId: UUID, val code: String, val kind: DiscountKind, val percent: Int?, val amountCents: Long?, val currency: String?,
    val minSubtotalCents: Long, val usageLimit: Int?, val oncePerCustomer: Boolean, val startsAt: Instant?, val endsAt: Instant?, val active: Boolean, val used: Int, val createdAt: Instant,
) {
    fun issue(now: Instant, purchaseCurrency: String, subtotalCents: Long): DiscountIssue? = when {
        !active || (startsAt != null && now < startsAt) -> DiscountIssue.NOT_ACTIVE
        endsAt != null && now >= endsAt -> DiscountIssue.EXPIRED
        usageLimit != null && used >= usageLimit -> DiscountIssue.USED_UP
        currency != null && currency != purchaseCurrency -> DiscountIssue.CURRENCY_MISMATCH
        subtotalCents < minSubtotalCents -> DiscountIssue.BELOW_MINIMUM
        else -> null
    }

    /** Nunca más que el subtotal. El porcentaje se redondea al centavo más cercano. */
    fun amountOff(subtotalCents: Long): Long = when (kind) {
        DiscountKind.PERCENT -> (Math.multiplyExact(subtotalCents, percent!!.toLong()) + 50) / 100
        DiscountKind.FIXED -> minOf(amountCents!!, subtotalCents)
        DiscountKind.FREE_SHIPPING -> 0
    }
}
