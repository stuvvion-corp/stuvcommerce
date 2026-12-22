package org.stuvvion.stuvcommerce.payments.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.payments.api.DeclineReason
import org.stuvvion.stuvcommerce.payments.api.NoticeHealth
import org.stuvvion.stuvcommerce.payments.api.PaymentHealthApi
import org.stuvvion.stuvcommerce.payments.api.PaymentTotals
import org.stuvvion.stuvcommerce.payments.api.PaymentsAwaitingPerson
import org.stuvvion.stuvcommerce.payments.application.port.input.WebhookResult
import org.stuvvion.stuvcommerce.payments.application.port.output.NoticeCounter
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcPaymentHealth(private val db: DatabaseClient) : PaymentHealthApi, NoticeCounter {

    private fun query(sql: String, org: UUID, from: Instant, to: Instant) = db.sql(sql).bind("org", org).bind("from", from.utc()).bind("to", to.utc())
    private val inPeriod = "FROM payments_payment WHERE org_id = :org AND created_at >= :from AND created_at < :to"
    private fun Readable.count(name: String) = long(name) ?: 0

    override suspend fun totals(organizationId: UUID, from: Instant, to: Instant): PaymentTotals =
        query(
            "SELECT count(*) FILTER (WHERE status = 'CAPTURED') AS captured, count(*) FILTER (WHERE status = 'DECLINED') AS declined, " +
                "count(*) FILTER (WHERE status = 'REFUNDED') AS refunded $inPeriod", organizationId, from, to,
        ).map { r, _ -> PaymentTotals(r.count("captured"), r.count("declined"), r.count("refunded")) }.awaitOne()

    override suspend fun declines(organizationId: UUID, from: Instant, to: Instant, limit: Int): List<DeclineReason> =
        query("SELECT coalesce(detail, 'declined') AS reason, count(*) AS n $inPeriod AND status = 'DECLINED' GROUP BY 1 ORDER BY n DESC, reason LIMIT :limit", organizationId, from, to)
            .bind("limit", limit).map { r, _ -> DeclineReason(r.get("reason", String::class.java)!!, r.count("n")) }.flow().toList()

    override suspend fun awaitingPerson(organizationId: UUID): PaymentsAwaitingPerson =
        db.sql(
            "SELECT count(*) FILTER (WHERE status = 'PENDING' AND sent) AS unconfirmed, count(*) FILTER (WHERE status = 'REVIEW') AS review " +
                "FROM payments_payment WHERE org_id = :org AND status IN ('PENDING','REVIEW')",
        ).bind("org", organizationId).map { r, _ -> PaymentsAwaitingPerson(r.count("unconfirmed"), r.count("review")) }.awaitOne()

    override suspend fun notices(organizationId: UUID, from: Instant, to: Instant): NoticeHealth =
        query(
            "SELECT CAST(sum(notices) FILTER (WHERE result = 'ACCEPTED') AS bigint) AS accepted, CAST(sum(notices) FILTER (WHERE result = 'REJECTED') AS bigint) AS rejected, " +
                "CAST(sum(notices) FILTER (WHERE result = 'RETRY_LATER') AS bigint) AS retried, max(last_at) FILTER (WHERE result = 'ACCEPTED') AS last_accepted " +
                "FROM payments_nuvei_notice WHERE org_id = :org AND last_at >= :from AND last_at < :to", organizationId, from, to,
        ).map { r, _ -> NoticeHealth(r.count("accepted"), r.count("rejected"), r.count("retried"), r.instant("last_accepted")) }.awaitOne()

    override suspend fun count(organizationId: UUID, result: WebhookResult, now: Instant) {
        db.sql(
            "INSERT INTO payments_nuvei_notice AS n (org_id, hour, result, notices, last_at) SELECT org_id, :hour, :result, 1, :now FROM payments_nuvei_account WHERE org_id = :org " +
                "ON CONFLICT (org_id, hour, result) DO UPDATE SET notices = n.notices + 1, last_at = excluded.last_at",
        ).bind("hour", now.truncatedTo(ChronoUnit.HOURS).utc()).bind("result", result.name).bind("now", now.utc()).bind("org", organizationId).fetch().awaitRowsUpdated()
    }
}
