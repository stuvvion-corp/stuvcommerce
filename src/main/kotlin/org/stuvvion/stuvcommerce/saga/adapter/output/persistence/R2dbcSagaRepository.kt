package org.stuvvion.stuvcommerce.saga.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.saga.application.port.output.SagaRepository
import org.stuvvion.stuvcommerce.saga.application.port.output.StepLogEntry
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.saga.domain.model.SagaLine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaState
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStatus
import org.stuvvion.stuvcommerce.saga.domain.model.SagaTotals
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.domain.Tender
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcSagaRepository(private val db: DatabaseClient) : SagaRepository {

    override suspend fun insertIfAbsent(state: SagaState): Pair<SagaState, Boolean> {
        val n = db.sql(
            "INSERT INTO saga_instance (id, org_id, idempotency_key, status, cursor_pos, attempts, next_attempt_at, failure_reason, resume_status, customer_email, customer_id, currency, payment_token, " +
                    "ship_recipient, ship_line1, ship_city, ship_postal_code, ship_country, discount_cents, discount_code, shipping_cents, shipping_method, gift_card_cents, tender, version, created_at, updated_at) " +
                    "VALUES (:id,:org,:ik,:st,0,0,:next,NULL,NULL,:em,:cust,:cur,:tok,:rc,:l1,:ci,:pc,:co,:dc,:dcode,:sc,:sm,:gc,:tender,0,:at,:at) ON CONFLICT (org_id, idempotency_key) DO NOTHING",
        ).bind("id", state.id).bind("org", state.organizationId).bind("ik", state.idempotencyKey).bind("st", state.status.name).bind("next", state.nextAttemptAt.utc())
            .bind("em", state.customerEmail).bindOrNull("cust", state.customerId, UUID::class.java).bind("cur", state.currency).bindOrNull("tok", state.paymentToken, String::class.java)
            .bind("rc", state.address.recipient).bind("l1", state.address.line1).bind("ci", state.address.city).bind("pc", state.address.postalCode).bind("co", state.address.country)
            .bind("dc", state.totals.discountCents).bindOrNull("dcode", state.totals.discountCode, String::class.java).bind("sc", state.totals.shippingCents).bindOrNull("sm", state.totals.shippingMethod, String::class.java)
            .bind("gc", state.totals.giftCardCents).bindOrNull("tender", state.tender?.name, String::class.java).bind("at", state.createdAt.utc()).fetch().awaitRowsUpdated()
        if (n == 1L) state.lines.forEach {
            db.sql("INSERT INTO saga_line (saga_id, sku, quantity, name, unit_cents, vat_percent) VALUES (:s,:sku,:q,:n,:u,:vat)").bind("s", state.id).bind("sku", it.sku).bind("q", it.quantity).bind("n", it.name).bind("u", it.unitCents).bindOrNull("vat", it.vatPercent, Int::class.javaObjectType).fetch().awaitRowsUpdated()
        }
        val existing = db.sql("SELECT * FROM saga_instance WHERE org_id = :org AND idempotency_key = :ik").bind("org", state.organizationId).bind("ik", state.idempotencyKey)
            .map { r, _ -> r.toState() }.awaitOneOrNull()!!
        return existing.withLines() to (n == 1L)
    }

    override suspend fun find(org: UUID, id: UUID): SagaState? =
        db.sql("SELECT * FROM saga_instance WHERE org_id = :org AND id = :id").bind("org", org).bind("id", id).map { r, _ -> r.toState() }.awaitOneOrNull()?.withLines()

    override suspend fun findDue(now: Instant, limit: Int): List<UUID> =
        db.sql("SELECT id FROM saga_instance WHERE status IN ('RUNNING','COMPENSATING') AND next_attempt_at <= :now ORDER BY next_attempt_at LIMIT :n")
            .bind("now", now.utc()).bind("n", limit).map { r, _ -> r.get("id", UUID::class.java)!! }.flow().toList()

    override suspend fun claim(id: UUID, now: Instant, leaseUntil: Instant): SagaState? =
        db.sql(
            "UPDATE saga_instance SET next_attempt_at = :lease, version = version + 1 " +
                    "WHERE id = :id AND status IN ('RUNNING','COMPENSATING') AND next_attempt_at <= :now RETURNING *",
        ).bind("lease", leaseUntil.utc()).bind("id", id).bind("now", now.utc()).map { r, _ -> r.toState() }.awaitOneOrNull()?.withLines()

    override suspend fun update(state: SagaState): Boolean =
        db.sql(
            "UPDATE saga_instance SET status = :st, cursor_pos = :cur, attempts = :att, next_attempt_at = :next, failure_reason = :why, resume_status = :rs, " +
                    "payment_token = :tok, version = version + 1, updated_at = :at WHERE id = :id AND version = :v",
        ).bind("st", state.status.name).bind("cur", state.cursor).bind("att", state.attempts).bind("next", state.nextAttemptAt.utc())
            .bindOrNull("why", state.failureReason, String::class.java).bindOrNull("rs", state.resumeStatus?.name, String::class.java)
            .bindOrNull("tok", state.paymentToken, String::class.java).bind("at", state.updatedAt.utc()).bind("id", state.id).bind("v", state.version)
            .fetch().awaitRowsUpdated() == 1L

    override suspend fun appendLog(sagaId: UUID, step: String, direction: String, outcome: String, detail: String?, at: Instant) {
        db.sql("INSERT INTO saga_step_log (saga_id, step, direction, outcome, detail, at) VALUES (:s,:st,:d,:o,:de,:at)")
            .bind("s", sagaId).bind("st", step).bind("d", direction).bind("o", outcome).bindOrNull("de", detail, String::class.java).bind("at", at.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun history(org: UUID, id: UUID): List<StepLogEntry> =
        db.sql("SELECT l.step, l.direction, l.outcome, l.detail, l.at FROM saga_step_log l JOIN saga_instance s ON s.id = l.saga_id WHERE s.org_id = :org AND s.id = :id ORDER BY l.id")
            .bind("org", org).bind("id", id)
            .map { r, _ -> StepLogEntry(r.get("step", String::class.java)!!, r.get("direction", String::class.java)!!, r.get("outcome", String::class.java)!!, r.get("detail", String::class.java), r.instant("at")!!) }
            .flow().toList()

    override suspend fun stuck(org: UUID, limit: Int): List<SagaState> =
        db.sql("SELECT * FROM saga_instance WHERE org_id = :org AND status = 'MANUAL_INTERVENTION' ORDER BY updated_at LIMIT :n").bind("org", org).bind("n", limit)
            .map { r, _ -> r.toState() }.flow().toList().map { it.withLines() }

    private suspend fun SagaState.withLines(): SagaState {
        val ls = db.sql("SELECT sku, quantity, name, unit_cents, vat_percent FROM saga_line WHERE saga_id = :s ORDER BY sku").bind("s", id)
            .map { r, _ -> SagaLine(r.get("sku", String::class.java)!!, r.get("quantity", Int::class.javaObjectType)!!, r.get("name", String::class.java)!!, r.long("unit_cents")!!, r.get("vat_percent", Int::class.javaObjectType)) }.flow().toList()
        return copy(lines = ls)
    }

    private fun Readable.toState() = SagaState(
        id = get("id", UUID::class.java)!!, organizationId = get("org_id", UUID::class.java)!!, idempotencyKey = get("idempotency_key", String::class.java)!!,
        status = SagaStatus.valueOf(get("status", String::class.java)!!), cursor = get("cursor_pos", Int::class.javaObjectType)!!,
        attempts = get("attempts", Int::class.javaObjectType)!!, nextAttemptAt = instant("next_attempt_at")!!, failureReason = get("failure_reason", String::class.java),
        resumeStatus = get("resume_status", String::class.java)?.let(SagaStatus::valueOf), customerEmail = get("customer_email", String::class.java)!!,
        currency = get("currency", String::class.java)!!.trim(), paymentToken = get("payment_token", String::class.java),
        address = SagaAddress(get("ship_recipient", String::class.java)!!, get("ship_line1", String::class.java)!!, get("ship_city", String::class.java)!!, get("ship_postal_code", String::class.java)!!, get("ship_country", String::class.java)!!.trim()),
        lines = emptyList(), version = get("version", Long::class.javaObjectType)!!, createdAt = instant("created_at")!!, updatedAt = instant("updated_at")!!,
        customerId = get("customer_id", UUID::class.java),
        totals = SagaTotals(long("discount_cents")!!, get("discount_code", String::class.java), long("shipping_cents")!!, get("shipping_method", String::class.java), long("gift_card_cents")!!),
        tender = get("tender", String::class.java)?.let(Tender::valueOf),
    )
}
