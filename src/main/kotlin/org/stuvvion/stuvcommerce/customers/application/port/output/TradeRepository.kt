package org.stuvvion.stuvcommerce.customers.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.customers.domain.model.AccountCharge
import org.stuvvion.stuvcommerce.customers.domain.model.TradeAccount

interface TradeRepository {
    /** Con [lock], bloquea la cuenta hasta el fin de la transacción: dos compras a la vez no superan el cupo. */
    suspend fun account(org: UUID, customerId: UUID, lock: Boolean = false): TradeAccount?
    suspend fun save(org: UUID, account: TradeAccount, now: Instant)
    suspend fun owed(org: UUID, customerId: UUID): Long
    suspend fun overdue(org: UUID, customerId: UUID, now: Instant): Boolean
    suspend fun charges(org: UUID, customerId: UUID, limit: Int): List<AccountCharge>
    suspend fun charge(org: UUID, ref: UUID): AccountCharge?
    suspend fun insertCharge(org: UUID, charge: AccountCharge)
    suspend fun settle(org: UUID, ref: UUID, now: Instant)
    suspend fun release(org: UUID, ref: UUID, now: Instant)
}
