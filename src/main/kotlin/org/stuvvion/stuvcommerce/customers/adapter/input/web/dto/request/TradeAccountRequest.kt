package org.stuvvion.stuvcommerce.customers.adapter.input.web.dto.request

import java.util.UUID
import org.stuvvion.stuvcommerce.customers.domain.model.TradeAccount

/** `creditDays` = 0: tiene descuento pero paga al comprar. */
data class TradeAccountRequest(val companyName: String, val currency: String, val discountPercent: Int = 0, val creditDays: Int = 0, val creditLimitCents: Long = 0) {
    fun toDomain(customerId: UUID) = TradeAccount(customerId, companyName, discountPercent, creditDays, creditLimitCents, currency)
}
