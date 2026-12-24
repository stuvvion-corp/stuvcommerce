package org.stuvvion.stuvcommerce.customers.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.customers.domain.model.AccountCharge
import org.stuvvion.stuvcommerce.customers.domain.model.TradeAccount

data class TradeStatement(val account: TradeAccount?, val owedCents: Long, val charges: List<AccountCharge>)

interface ManageTrade {
    suspend fun statement(organizationId: UUID, customerId: UUID): TradeStatement
    suspend fun save(organizationId: UUID, account: TradeAccount): TradeStatement
    /** El cliente pagó esta compra a crédito. Repetirlo no cambia nada. */
    suspend fun settle(organizationId: UUID, ref: UUID): AccountCharge
}
