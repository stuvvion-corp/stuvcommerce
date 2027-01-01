package org.stuvvion.stuvcommerce.payments.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentRepository
import org.stuvvion.stuvcommerce.payments.domain.model.Payment
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentStatus
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcPaymentRepository(private val db: DatabaseClient) : PaymentRepository {

    override suspend fun find(org: UUID, ref: UUID): Payment? =
        db.sql("SELECT * FROM payments_payment WHERE org_id = :org AND ref = :ref").bind("org", org).bind("ref", ref).map { r, _ -> r.toPayment() }.awaitOneOrNull()

    override suspend fun findById(org: UUID, id: UUID): Payment? =
        db.sql("SELECT * FROM payments_payment WHERE org_id = :org AND id = :id").bind("org", org).bind("id", id).map { r, _ -> r.toPayment() }.awaitOneOrNull()

    override suspend fun list(org: UUID, status: PaymentStatus?, limit: Int, before: Instant?): List<Payment> =
        db.sql(
            "SELECT * FROM payments_payment WHERE org_id = :org AND (CAST(:st AS text) IS NULL OR status = :st) " +
                "AND (CAST(:before AS timestamptz) IS NULL OR created_at < :before) ORDER BY created_at DESC, id LIMIT :limit",
        ).bind("org", org).bind("limit", limit).bindOrNull("st", status?.name, String::class.java).bindOrNull("before", before?.utc(), OffsetDateTime::class.java)
            .map { r, _ -> r.toPayment() }.flow().toList()

    override suspend fun insertIfAbsent(org: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, now: Instant): Payment {
        db.sql(
            "INSERT INTO payments_payment (id, org_id, ref, order_id, amount_cents, currency, status, created_at, updated_at) " +
                "VALUES (:id,:org,:ref,:o,:amt,:cur,'PENDING',:at,:at) ON CONFLICT (org_id, ref) DO NOTHING",
        ).bind("id", UUID.randomUUID()).bind("org", org).bind("ref", ref).bind("o", orderId).bind("amt", amountCents).bind("cur", currency).bind("at", now.utc()).fetch().awaitRowsUpdated()
        return find(org, ref)!!
    }

    override suspend fun claimSend(org: UUID, id: UUID, now: Instant): Boolean =
        db.sql("UPDATE payments_payment SET sent = true, updated_at = :at WHERE org_id = :org AND id = :id AND status = 'PENDING' AND NOT sent")
            .bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated() == 1L

    override suspend fun releaseSend(org: UUID, id: UUID, now: Instant) {
        db.sql("UPDATE payments_payment SET sent = false, updated_at = :at WHERE org_id = :org AND id = :id AND status = 'PENDING' AND gateway_ref IS NULL")
            .bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun setRedirect(org: UUID, id: UUID, gatewayRef: String, url: String, now: Instant) {
        db.sql("UPDATE payments_payment SET gateway_ref = :g, redirect_url = :u, updated_at = :at WHERE org_id = :org AND id = :id AND status = 'PENDING'")
            .bind("g", gatewayRef).bind("u", url).bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun transition(org: UUID, id: UUID, from: PaymentStatus, to: PaymentStatus, gatewayRef: String?, detail: String?, now: Instant): Boolean =
        db.sql(
            "UPDATE payments_payment SET status = :to, gateway_ref = COALESCE(CAST(:g AS text), gateway_ref), detail = :d, updated_at = :at " +
                "WHERE org_id = :org AND id = :id AND status = :from",
        ).bind("to", to.name).bindOrNull("g", gatewayRef, String::class.java).bindOrNull("d", detail, String::class.java).bind("at", now.utc())
            .bind("org", org).bind("id", id).bind("from", from.name).fetch().awaitRowsUpdated() == 1L

    private fun Readable.toPayment() = Payment(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("ref", UUID::class.java)!!, get("order_id", UUID::class.java)!!,
        get("amount_cents", Long::class.javaObjectType)!!, get("currency", String::class.java)!!.trim(), PaymentStatus.valueOf(get("status", String::class.java)!!),
        get("sent", Boolean::class.javaObjectType)!!, get("gateway_ref", String::class.java), get("detail", String::class.java), instant("created_at")!!,
        get("redirect_url", String::class.java),
    )
}
