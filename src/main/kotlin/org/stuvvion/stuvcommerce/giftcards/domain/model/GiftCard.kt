package org.stuvvion.stuvcommerce.giftcards.domain.model

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardIssue

data class GiftCard(
    val id: UUID, val organizationId: UUID, val codeLast4: String, val currency: String, val initialCents: Long, val balanceCents: Long,
    val active: Boolean, val expiresAt: Instant?, val note: String?, val createdAt: Instant,
) {
    fun issue(now: Instant, forCurrency: String): GiftCardIssue? = when {
        !active -> GiftCardIssue.INACTIVE
        expiresAt != null && now >= expiresAt -> GiftCardIssue.EXPIRED
        currency != forCurrency -> GiftCardIssue.CURRENCY_MISMATCH
        balanceCents == 0L -> GiftCardIssue.EMPTY
        else -> null
    }
}
