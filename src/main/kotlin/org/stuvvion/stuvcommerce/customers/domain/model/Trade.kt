package org.stuvvion.stuvcommerce.customers.domain.model

import java.time.Instant
import java.util.UUID

data class TradeAccount(val customerId: UUID, val companyName: String, val discountPercent: Int, val creditDays: Int, val creditLimitCents: Long, val currency: String)

data class AccountCharge(
    val ref: UUID, val customerId: UUID, val amountCents: Long, val currency: String, val dueAt: Instant, val createdAt: Instant, val settledAt: Instant?, val releasedAt: Instant?,
) {
    val owed: Boolean get() = settledAt == null && releasedAt == null
}
