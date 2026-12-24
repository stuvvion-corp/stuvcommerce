package org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.customers.application.port.input.TradeStatement
import org.stuvvion.stuvcommerce.customers.domain.model.AccountCharge

data class TradeAccountResponse(val companyName: String, val currency: String, val discountPercent: Int, val creditDays: Int, val creditLimitCents: Long)
data class AccountChargeResponse(val ref: UUID, val amountCents: Long, val currency: String, val dueAt: Instant, val createdAt: Instant, val settledAt: Instant?, val releasedAt: Instant?)
data class TradeStatementResponse(val account: TradeAccountResponse?, val owedCents: Long, val charges: List<AccountChargeResponse>)

fun AccountCharge.toResponse() = AccountChargeResponse(ref, amountCents, currency, dueAt, createdAt, settledAt, releasedAt)
fun TradeStatement.toResponse() = TradeStatementResponse(
    account?.let { TradeAccountResponse(it.companyName, it.currency, it.discountPercent, it.creditDays, it.creditLimitCents) }, owedCents, charges.map { it.toResponse() },
)
