package org.stuvvion.stuvcommerce.customers.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.customers.application.port.output.CustomerRepository
import org.stuvvion.stuvcommerce.customers.domain.model.Customer
import org.stuvvion.stuvcommerce.customers.domain.model.CustomerAddress
import org.stuvvion.stuvcommerce.customers.domain.model.CustomerCredential
import org.stuvvion.stuvcommerce.customers.domain.model.PasswordReset
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcCustomerRepository(private val db: DatabaseClient) : CustomerRepository {

    override suspend fun register(org: UUID, email: String, name: String, phone: String?, passwordHash: String, now: Instant): Customer? =
        db.sql(
            "INSERT INTO customers_customer (id, org_id, email, name, phone, password_hash, created_at, updated_at) VALUES (:id,:org,:em,:n,:ph,:pw,:at,:at) " +
                "ON CONFLICT (org_id, email) DO UPDATE SET name = excluded.name, phone = excluded.phone, password_hash = excluded.password_hash, updated_at = excluded.updated_at " +
                "WHERE customers_customer.password_hash IS NULL RETURNING *",
        ).bind("id", UUID.randomUUID()).bind("org", org).bind("em", email).bind("n", name).bindOrNull("ph", phone, String::class.java).bind("pw", passwordHash)
            .bind("at", now.utc()).map { r, _ -> r.toCustomer() }.awaitOneOrNull()

    override suspend fun insertGuestIfAbsent(org: UUID, email: String, name: String, now: Instant) {
        db.sql("INSERT INTO customers_customer (id, org_id, email, name, created_at, updated_at) VALUES (:id,:org,:em,:n,:at,:at) ON CONFLICT (org_id, email) DO NOTHING")
            .bind("id", UUID.randomUUID()).bind("org", org).bind("em", email).bind("n", name).bind("at", now.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun credential(org: UUID, email: String): CustomerCredential? =
        db.sql("SELECT * FROM customers_customer WHERE org_id = :org AND email = :em AND password_hash IS NOT NULL").bind("org", org).bind("em", email)
            .map { r, _ -> CustomerCredential(r.toCustomer(), r.get("password_hash", String::class.java)!!, r.get("failed_attempts", Int::class.javaObjectType)!!, r.instant("locked_until")) }
            .awaitOneOrNull()

    override suspend fun recordFailure(org: UUID, id: UUID, maxAttempts: Int, lockedUntil: Instant) {
        db.sql(
            "UPDATE customers_customer SET failed_attempts = CASE WHEN failed_attempts + 1 >= :max THEN 0 ELSE failed_attempts + 1 END, " +
                "locked_until = CASE WHEN failed_attempts + 1 >= :max THEN :until ELSE locked_until END WHERE org_id = :org AND id = :id",
        ).bind("max", maxAttempts).bind("until", lockedUntil.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun clearFailures(org: UUID, id: UUID) {
        db.sql("UPDATE customers_customer SET failed_attempts = 0, locked_until = NULL WHERE org_id = :org AND id = :id AND (failed_attempts > 0 OR locked_until IS NOT NULL)")
            .bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun find(org: UUID, id: UUID): Customer? =
        db.sql("SELECT * FROM customers_customer WHERE org_id = :org AND id = :id AND erased_at IS NULL").bind("org", org).bind("id", id).map { r, _ -> r.toCustomer() }.awaitOneOrNull()

    override suspend fun list(org: UUID, limit: Int, before: Instant?, query: String?): List<Customer> =
        db.sql(
            "SELECT * FROM customers_customer WHERE org_id = :org AND erased_at IS NULL AND (CAST(:before AS timestamptz) IS NULL OR created_at < :before) " +
                "AND (CAST(:q AS text) IS NULL OR position(:q in email) > 0 OR position(:q in lower(name)) > 0) ORDER BY created_at DESC, id LIMIT :limit",
        ).bind("org", org).bind("limit", limit).bindOrNull("before", before?.utc(), OffsetDateTime::class.java).bindOrNull("q", query, String::class.java)
            .map { r, _ -> r.toCustomer() }.flow().toList()

    override suspend fun update(customer: Customer, now: Instant) {
        db.sql("UPDATE customers_customer SET name = :n, phone = :ph, updated_at = :at WHERE org_id = :org AND id = :id AND erased_at IS NULL")
            .bind("n", customer.name).bindOrNull("ph", customer.phone, String::class.java).bind("at", now.utc()).bind("org", customer.organizationId).bind("id", customer.id)
            .fetch().awaitRowsUpdated()
    }

    override suspend fun erase(org: UUID, id: UUID, now: Instant): Boolean {
        val n = db.sql(
            "UPDATE customers_customer SET email = 'erased-' || id, name = '', phone = NULL, password_hash = NULL, cart_reminders = false, erased_at = :at, updated_at = :at " +
                "WHERE org_id = :org AND id = :id AND erased_at IS NULL",
        ).bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
        if (n != 1L) return false
        db.sql("DELETE FROM customers_address WHERE org_id = :org AND customer_id = :id").bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
        db.sql("UPDATE customers_trade SET company_name = '', credit_days = 0 WHERE org_id = :org AND customer_id = :id").bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
        db.sql("DELETE FROM customers_password_reset WHERE org_id = :org AND customer_id = :id").bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
        db.sql("UPDATE customers_session SET revoked_at = :at WHERE org_id = :org AND customer_id = :id AND revoked_at IS NULL")
            .bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
        return true
    }

    override suspend fun openSession(org: UUID, customerId: UUID, tokenHash: String, now: Instant, expiresAt: Instant) {
        db.sql("INSERT INTO customers_session (token_hash, org_id, customer_id, created_at, expires_at) VALUES (:h,:org,:c,:at,:ex)")
            .bind("h", tokenHash).bind("org", org).bind("c", customerId).bind("at", now.utc()).bind("ex", expiresAt.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun findBySession(org: UUID, tokenHash: String, now: Instant): Customer? =
        db.sql(
            "SELECT c.* FROM customers_session s JOIN customers_customer c ON c.org_id = s.org_id AND c.id = s.customer_id " +
                "WHERE s.token_hash = :h AND s.org_id = :org AND s.revoked_at IS NULL AND s.expires_at > :now AND c.erased_at IS NULL",
        ).bind("h", tokenHash).bind("org", org).bind("now", now.utc()).map { r, _ -> r.toCustomer() }.awaitOneOrNull()

    override suspend fun revokeSession(org: UUID, tokenHash: String, now: Instant) {
        db.sql("UPDATE customers_session SET revoked_at = :at WHERE token_hash = :h AND org_id = :org AND revoked_at IS NULL")
            .bind("at", now.utc()).bind("h", tokenHash).bind("org", org).fetch().awaitRowsUpdated()
    }

    override suspend fun setCartReminders(org: UUID, id: UUID, enabled: Boolean, now: Instant) {
        db.sql("UPDATE customers_customer SET cart_reminders = :v, updated_at = :at WHERE org_id = :org AND id = :id AND erased_at IS NULL")
            .bind("v", enabled).bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun passwordReset(org: UUID, customerId: UUID): PasswordReset? =
        db.sql("SELECT * FROM customers_password_reset WHERE org_id = :org AND customer_id = :c").bind("org", org).bind("c", customerId).map { r, _ ->
            PasswordReset(customerId, r.get("code_hash", String::class.java)!!, r.get("attempts", Int::class.javaObjectType)!!, r.instant("expires_at")!!, r.instant("created_at")!!)
        }.awaitOneOrNull()

    override suspend fun savePasswordReset(org: UUID, reset: PasswordReset) {
        db.sql(
            "INSERT INTO customers_password_reset (org_id, customer_id, code_hash, attempts, expires_at, created_at) VALUES (:org,:c,:h,0,:exp,:at) " +
                "ON CONFLICT (org_id, customer_id) DO UPDATE SET code_hash = :h, attempts = 0, expires_at = :exp, created_at = :at",
        ).bind("org", org).bind("c", reset.customerId).bind("h", reset.codeHash).bind("exp", reset.expiresAt.utc()).bind("at", reset.createdAt.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun useResetAttempt(org: UUID, customerId: UUID, maxAttempts: Int, now: Instant): Boolean =
        db.sql("UPDATE customers_password_reset SET attempts = attempts + 1 WHERE org_id = :org AND customer_id = :c AND attempts < :max AND expires_at > :now")
            .bind("org", org).bind("c", customerId).bind("max", maxAttempts).bind("now", now.utc()).fetch().awaitRowsUpdated() == 1L

    override suspend fun consumePasswordReset(org: UUID, customerId: UUID, codeHash: String): Boolean =
        db.sql("DELETE FROM customers_password_reset WHERE org_id = :org AND customer_id = :c AND code_hash = :h")
            .bind("org", org).bind("c", customerId).bind("h", codeHash).fetch().awaitRowsUpdated() == 1L

    override suspend fun changePassword(org: UUID, customerId: UUID, passwordHash: String, now: Instant) {
        db.sql("UPDATE customers_customer SET password_hash = :pw, failed_attempts = 0, locked_until = NULL, updated_at = :at WHERE org_id = :org AND id = :id AND erased_at IS NULL")
            .bind("pw", passwordHash).bind("at", now.utc()).bind("org", org).bind("id", customerId).fetch().awaitRowsUpdated()
        db.sql("UPDATE customers_session SET revoked_at = :at WHERE org_id = :org AND customer_id = :id AND revoked_at IS NULL")
            .bind("at", now.utc()).bind("org", org).bind("id", customerId).fetch().awaitRowsUpdated()
    }

    override suspend fun addresses(org: UUID, customerId: UUID): List<CustomerAddress> =
        db.sql("SELECT * FROM customers_address WHERE org_id = :org AND customer_id = :c ORDER BY is_default DESC, created_at, id").bind("org", org).bind("c", customerId)
            .map { r, _ -> r.toAddress() }.flow().toList()

    override suspend fun saveAddress(org: UUID, customerId: UUID, address: CustomerAddress, now: Instant): Boolean =
        db.sql(
            "INSERT INTO customers_address (id, org_id, customer_id, label, recipient, line1, city, postal_code, country, is_default, created_at) " +
                "VALUES (:id,:org,:c,:l,:r,:l1,:ci,:pc,:co,:d,:at) ON CONFLICT (id) DO UPDATE SET label = excluded.label, recipient = excluded.recipient, line1 = excluded.line1, " +
                "city = excluded.city, postal_code = excluded.postal_code, country = excluded.country, is_default = excluded.is_default " +
                "WHERE customers_address.org_id = excluded.org_id AND customers_address.customer_id = excluded.customer_id",
        ).bind("id", address.id).bind("org", org).bind("c", customerId).bind("l", address.label).bind("r", address.recipient).bind("l1", address.line1)
            .bind("ci", address.city).bind("pc", address.postalCode).bind("co", address.country).bind("d", address.isDefault).bind("at", now.utc())
            .fetch().awaitRowsUpdated() == 1L

    override suspend fun clearDefault(org: UUID, customerId: UUID) {
        db.sql("UPDATE customers_address SET is_default = false WHERE org_id = :org AND customer_id = :c AND is_default").bind("org", org).bind("c", customerId).fetch().awaitRowsUpdated()
    }

    override suspend fun deleteAddress(org: UUID, customerId: UUID, id: UUID): Boolean =
        db.sql("DELETE FROM customers_address WHERE org_id = :org AND customer_id = :c AND id = :id").bind("org", org).bind("c", customerId).bind("id", id).fetch().awaitRowsUpdated() == 1L

    private fun Readable.toCustomer() = Customer(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("email", String::class.java)!!, get("name", String::class.java)!!,
        get("phone", String::class.java), get("password_hash", String::class.java) != null, instant("created_at")!!, get("cart_reminders", Boolean::class.javaObjectType)!!,
    )

    private fun Readable.toAddress() = CustomerAddress(
        get("id", UUID::class.java)!!, get("label", String::class.java)!!, get("recipient", String::class.java)!!, get("line1", String::class.java)!!,
        get("city", String::class.java)!!, get("postal_code", String::class.java)!!, get("country", String::class.java)!!.trim(), get("is_default", Boolean::class.javaObjectType)!!,
    )
}
