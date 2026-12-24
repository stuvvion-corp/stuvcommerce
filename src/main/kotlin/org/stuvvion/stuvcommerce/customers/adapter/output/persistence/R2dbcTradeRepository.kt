package org.stuvvion.stuvcommerce.customers.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.customers.application.port.output.TradeRepository
import org.stuvvion.stuvcommerce.customers.domain.model.AccountCharge
import org.stuvvion.stuvcommerce.customers.domain.model.TradeAccount
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcTradeRepository(private val db: DatabaseClient) : TradeRepository {

    override suspend fun account(org: UUID, customerId: UUID, lock: Boolean): TradeAccount? =
        db.sql("SELECT * FROM customers_trade WHERE org_id = :org AND customer_id = :c" + if (lock) " FOR UPDATE" else "").bind("org", org).bind("c", customerId)
            .map { r, _ ->
                TradeAccount(customerId, r.get("company_name", String::class.java)!!, r.get("discount_percent", Int::class.javaObjectType)!!, r.get("credit_days", Int::class.javaObjectType)!!,
                    r.long("credit_limit_cents")!!, r.get("currency", String::class.java)!!.trim())
            }.awaitOneOrNull()

    override suspend fun save(org: UUID, account: TradeAccount, now: Instant) {
        db.sql(
            "INSERT INTO customers_trade (org_id, customer_id, company_name, discount_percent, credit_days, credit_limit_cents, currency, updated_at) VALUES (:org,:c,:n,:d,:days,:lim,:cur,:at) " +
                "ON CONFLICT (org_id, customer_id) DO UPDATE SET company_name = excluded.company_name, discount_percent = excluded.discount_percent, credit_days = excluded.credit_days, " +
                "credit_limit_cents = excluded.credit_limit_cents, currency = excluded.currency, updated_at = excluded.updated_at",
        ).bind("org", org).bind("c", account.customerId).bind("n", account.companyName).bind("d", account.discountPercent).bind("days", account.creditDays)
            .bind("lim", account.creditLimitCents).bind("cur", account.currency).bind("at", now.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun owed(org: UUID, customerId: UUID): Long =
        db.sql("SELECT coalesce(sum(amount_cents), 0)::bigint AS owed FROM customers_charge WHERE org_id = :org AND customer_id = :c AND settled_at IS NULL AND released_at IS NULL")
            .bind("org", org).bind("c", customerId).map { r, _ -> r.get("owed", Long::class.javaObjectType)!! }.awaitOne()

    override suspend fun overdue(org: UUID, customerId: UUID, now: Instant): Boolean =
        db.sql("SELECT EXISTS (SELECT 1 FROM customers_charge WHERE org_id = :org AND customer_id = :c AND settled_at IS NULL AND released_at IS NULL AND due_at < :now) AS late")
            .bind("org", org).bind("c", customerId).bind("now", now.utc()).map { r, _ -> r.get("late", Boolean::class.javaObjectType)!! }.awaitOne()

    override suspend fun charges(org: UUID, customerId: UUID, limit: Int): List<AccountCharge> =
        db.sql("SELECT * FROM customers_charge WHERE org_id = :org AND customer_id = :c ORDER BY created_at DESC, ref LIMIT :n")
            .bind("org", org).bind("c", customerId).bind("n", limit).map { r, _ -> r.toCharge() }.flow().toList()

    override suspend fun charge(org: UUID, ref: UUID): AccountCharge? =
        db.sql("SELECT * FROM customers_charge WHERE org_id = :org AND ref = :ref").bind("org", org).bind("ref", ref).map { r, _ -> r.toCharge() }.awaitOneOrNull()

    override suspend fun insertCharge(org: UUID, charge: AccountCharge) {
        db.sql("INSERT INTO customers_charge (org_id, ref, customer_id, amount_cents, currency, due_at, created_at) VALUES (:org,:ref,:c,:a,:cur,:due,:at) ON CONFLICT DO NOTHING")
            .bind("org", org).bind("ref", charge.ref).bind("c", charge.customerId).bind("a", charge.amountCents).bind("cur", charge.currency).bind("due", charge.dueAt.utc())
            .bind("at", charge.createdAt.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun settle(org: UUID, ref: UUID, now: Instant) {
        db.sql("UPDATE customers_charge SET settled_at = :at WHERE org_id = :org AND ref = :ref AND settled_at IS NULL AND released_at IS NULL")
            .bind("at", now.utc()).bind("org", org).bind("ref", ref).fetch().awaitRowsUpdated()
    }

    override suspend fun release(org: UUID, ref: UUID, now: Instant) {
        db.sql("UPDATE customers_charge SET released_at = :at WHERE org_id = :org AND ref = :ref AND released_at IS NULL")
            .bind("at", now.utc()).bind("org", org).bind("ref", ref).fetch().awaitRowsUpdated()
    }

    private fun Readable.toCharge() = AccountCharge(
        get("ref", UUID::class.java)!!, get("customer_id", UUID::class.java)!!, long("amount_cents")!!, get("currency", String::class.java)!!.trim(),
        instant("due_at")!!, instant("created_at")!!, instant("settled_at"), instant("released_at"),
    )
}
