package org.stuvvion.stuvcommerce.payments.adapter.output.persistence

import java.time.Instant
import java.util.UUID
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentRecord
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentRepository
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcPaymentRepository(private val db: DatabaseClient) : PaymentRepository {

    override suspend fun find(org: UUID, ref: UUID): PaymentRecord? =
        db.sql("SELECT id, ref, status, gateway_ref, detail FROM payments_payment WHERE org_id = :org AND ref = :ref").bind("org", org).bind("ref", ref)
            .map { r, _ -> PaymentRecord(r.get("id", UUID::class.java)!!, r.get("ref", UUID::class.java)!!, r.get("status", String::class.java)!!, r.get("gateway_ref", String::class.java), r.get("detail", String::class.java)) }
            .awaitOneOrNull()

    override suspend fun insertIfAbsent(org: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, status: String, gatewayRef: String?, detail: String?, now: Instant): PaymentRecord {
        db.sql(
            "INSERT INTO payments_payment (id, org_id, ref, order_id, amount_cents, currency, status, gateway_ref, detail, created_at, updated_at) " +
                "VALUES (:id,:org,:ref,:o,:amt,:cur,:st,:g,:d,:at,:at) ON CONFLICT (org_id, ref) DO NOTHING",
        ).bind("id", UUID.randomUUID()).bind("org", org).bind("ref", ref).bind("o", orderId).bind("amt", amountCents).bind("cur", currency).bind("st", status)
            .bindOrNull("g", gatewayRef, String::class.java).bindOrNull("d", detail, String::class.java).bind("at", now.utc()).fetch().awaitRowsUpdated()
        return find(org, ref)!!
    }

    override suspend fun markRefunded(org: UUID, ref: UUID, now: Instant) {
        db.sql("UPDATE payments_payment SET status = 'REFUNDED', updated_at = :at WHERE org_id = :org AND ref = :ref AND status = 'CAPTURED'")
            .bind("at", now.utc()).bind("org", org).bind("ref", ref).fetch().awaitRowsUpdated()
    }
}
