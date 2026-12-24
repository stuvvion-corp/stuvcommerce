package org.stuvvion.stuvcommerce.giftcards.adapter.input.web.dto.request

import java.time.Instant

data class IssueGiftCardRequest(val amountCents: Long, val currency: String, val expiresAt: Instant? = null, val note: String? = null)
data class GiftCardStatusRequest(val active: Boolean)
