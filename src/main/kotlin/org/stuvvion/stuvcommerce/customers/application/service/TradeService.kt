package org.stuvvion.stuvcommerce.customers.application.service

import java.time.Clock
import java.time.Duration
import java.util.UUID
import org.stuvvion.stuvcommerce.customers.api.TradeApi
import org.stuvvion.stuvcommerce.customers.api.TradeTerms
import org.stuvvion.stuvcommerce.customers.application.port.input.ManageTrade
import org.stuvvion.stuvcommerce.customers.application.port.input.TradeStatement
import org.stuvvion.stuvcommerce.customers.application.port.output.CustomerRepository
import org.stuvvion.stuvcommerce.customers.application.port.output.TradeRepository
import org.stuvvion.stuvcommerce.customers.domain.model.AccountCharge
import org.stuvvion.stuvcommerce.customers.domain.model.TradeAccount
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

class TradeService(private val repo: TradeRepository, private val customers: CustomerRepository, private val tx: TransactionRunner, private val clock: Clock) : ManageTrade, TradeApi {

    override suspend fun terms(organizationId: UUID, customerId: UUID): TradeTerms? {
        val a = repo.account(organizationId, customerId) ?: return null
        // Con algo vencido no se fía más hasta que pague.
        val available = if (a.creditDays == 0) null else if (repo.overdue(organizationId, customerId, clock.instant())) 0
        else maxOf(0, a.creditLimitCents - repo.owed(organizationId, customerId))
        return TradeTerms(a.discountPercent, a.creditDays, available, a.currency)
    }

    override suspend fun charge(organizationId: UUID, ref: UUID, customerId: UUID, currency: String, amountCents: Long) = tx.inTransaction {
        val a = repo.account(organizationId, customerId, lock = true)
        if (a == null || a.creditDays == 0 || a.currency != currency) throw ConflictException("credit_not_available")
        if (repo.charge(organizationId, ref) != null) return@inTransaction
        val now = clock.instant()
        if (repo.overdue(organizationId, customerId, now)) throw ConflictException("credit_overdue")
        if (repo.owed(organizationId, customerId) + amountCents > a.creditLimitCents) throw ConflictException("credit_limit_exceeded")
        repo.insertCharge(organizationId, AccountCharge(ref, customerId, amountCents, currency, now.plus(Duration.ofDays(a.creditDays.toLong())), now, null, null))
    }

    override suspend fun release(organizationId: UUID, ref: UUID) = repo.release(organizationId, ref, clock.instant())

    override suspend fun statement(organizationId: UUID, customerId: UUID): TradeStatement {
        customers.find(organizationId, customerId) ?: throw NotFoundException("customer not found")
        return TradeStatement(repo.account(organizationId, customerId), repo.owed(organizationId, customerId), repo.charges(organizationId, customerId, 200))
    }

    override suspend fun save(organizationId: UUID, account: TradeAccount): TradeStatement {
        val c = customers.find(organizationId, account.customerId) ?: throw NotFoundException("customer not found")
        if (!c.hasAccount) throw ConflictException("the customer needs an account to buy on business terms")
        val company = account.companyName.trim()
        val currency = account.currency.trim().uppercase()
        if (company.isEmpty() || company.length > 200) throw InvalidInputException("companyName is required")
        if (account.discountPercent !in 0..90) throw InvalidInputException("discountPercent must be between 0 and 90")
        if (account.creditDays !in 0..180) throw InvalidInputException("creditDays must be between 0 and 180")
        if (account.creditLimitCents !in 0..MAX_CENTS) throw InvalidInputException("invalid creditLimitCents")
        if (currency.length != 3 || !currency.all { it in 'A'..'Z' }) throw InvalidInputException("invalid currency")
        repo.save(organizationId, account.copy(companyName = company, currency = currency), clock.instant())
        return statement(organizationId, account.customerId)
    }

    override suspend fun settle(organizationId: UUID, ref: UUID): AccountCharge {
        repo.settle(organizationId, ref, clock.instant())
        val charge = repo.charge(organizationId, ref) ?: throw NotFoundException("charge not found")
        if (charge.releasedAt != null) throw ConflictException("the purchase was cancelled or refunded")
        return charge
    }

    private companion object { const val MAX_CENTS = 100_000_000_00L }
}
