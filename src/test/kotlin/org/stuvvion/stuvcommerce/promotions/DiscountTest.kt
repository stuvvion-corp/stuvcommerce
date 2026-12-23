package org.stuvvion.stuvcommerce.promotions

import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import org.stuvvion.stuvcommerce.promotions.api.DiscountIssue
import org.stuvvion.stuvcommerce.promotions.domain.model.Discount
import org.stuvvion.stuvcommerce.promotions.domain.model.DiscountKind

class DiscountTest {
    private val now = Instant.parse("2026-12-23T12:00:00Z")
    private val base = Discount(UUID.randomUUID(), UUID.randomUUID(), "X", DiscountKind.PERCENT, 15, null, null, 0, null, false, null, null, true, 0, now)

    @Test fun `percentages round to the nearest cent and a fixed amount never exceeds the purchase`() {
        assertEquals(listOf(150L, 2L, 1L, 0L), listOf(1000L, 10L, 5L, 3L).map(base::amountOff))
        val fixed = base.copy(kind = DiscountKind.FIXED, percent = null, amountCents = 500, currency = "USD")
        assertEquals(listOf(500L, 300L), listOf(900L, 300L).map(fixed::amountOff))
        assertEquals(1000, base.copy(percent = 100).amountOff(1000))
    }

    @Test fun `each reason not to apply is told apart`() {
        fun issue(d: Discount, subtotal: Long = 1000) = d.issue(now, "USD", subtotal)
        assertEquals(null, issue(base.copy(startsAt = now, endsAt = now.plusSeconds(1))))
        assertEquals(DiscountIssue.NOT_ACTIVE, issue(base.copy(active = false)))
        assertEquals(DiscountIssue.NOT_ACTIVE, issue(base.copy(startsAt = now.plusSeconds(1))))
        assertEquals(DiscountIssue.EXPIRED, issue(base.copy(endsAt = now)))
        assertEquals(DiscountIssue.USED_UP, issue(base.copy(usageLimit = 2, used = 2)))
        assertEquals(DiscountIssue.CURRENCY_MISMATCH, issue(base.copy(currency = "EUR")))
        assertEquals(DiscountIssue.BELOW_MINIMUM, issue(base.copy(currency = "USD", minSubtotalCents = 1001)))
    }
}
