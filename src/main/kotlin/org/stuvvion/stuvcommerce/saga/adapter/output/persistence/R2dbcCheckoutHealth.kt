package org.stuvvion.stuvcommerce.saga.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.saga.api.CheckoutDuration
import org.stuvvion.stuvcommerce.saga.api.CheckoutFailure
import org.stuvvion.stuvcommerce.saga.api.CheckoutHealthApi
import org.stuvvion.stuvcommerce.saga.api.CheckoutPoint
import org.stuvvion.stuvcommerce.saga.api.CheckoutTotals
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc
import org.stuvvion.stuvcommerce.shared.domain.TimeBucket

class R2dbcCheckoutHealth(private val db: DatabaseClient) : CheckoutHealthApi {

    private fun query(sql: String, org: UUID, from: Instant, to: Instant) = db.sql(sql).bind("org", org).bind("from", from.utc()).bind("to", to.utc())
    private val inPeriod = "FROM saga_instance WHERE org_id = :org AND created_at >= :from AND created_at < :to"
    private val counts = "count(*) AS total, count(*) FILTER (WHERE status = 'COMPLETED') AS completed, count(*) FILTER (WHERE status = 'COMPENSATED') AS failed"
    private fun Readable.count(name: String) = long(name) ?: 0

    override suspend fun totals(organizationId: UUID, from: Instant, to: Instant): CheckoutTotals =
        query("SELECT $counts, count(*) FILTER (WHERE status = 'MANUAL_INTERVENTION') AS review $inPeriod", organizationId, from, to).map { r, _ ->
            val total = r.count("total"); val completed = r.count("completed"); val failed = r.count("failed"); val review = r.count("review")
            CheckoutTotals(total, completed, failed, review, total - completed - failed - review)
        }.awaitOne()

    override suspend fun duration(organizationId: UUID, from: Instant, to: Instant): CheckoutDuration =
        query(
            "SELECT CAST(percentile_cont(0.5) WITHIN GROUP (ORDER BY ms) AS bigint) AS p50, CAST(percentile_cont(0.95) WITHIN GROUP (ORDER BY ms) AS bigint) AS p95 " +
                "FROM (SELECT extract(epoch FROM updated_at - created_at) * 1000 AS ms $inPeriod AND status = 'COMPLETED') d", organizationId, from, to,
        ).map { r, _ -> CheckoutDuration(r.long("p50"), r.long("p95")) }.awaitOne()

    override suspend fun series(organizationId: UUID, from: Instant, to: Instant, bucket: TimeBucket): List<CheckoutPoint> =
        query(
            "WITH hits AS (SELECT date_trunc(:unit, created_at, '${TimeBucket.ZONE}') AS t, $counts $inPeriod GROUP BY 1) " +
                "SELECT g.t, h.total, h.completed, h.failed FROM generate_series(date_trunc(:unit, CAST(:from AS timestamptz), '${TimeBucket.ZONE}'), CAST(:to AS timestamptz), " +
                "CAST('1 ' || :unit AS interval)) AS g(t) LEFT JOIN hits h ON h.t = g.t ORDER BY g.t", organizationId, from, to,
        ).bind("unit", bucket.unit).map { r, _ -> CheckoutPoint(r.instant("t")!!, r.count("total"), r.count("completed"), r.count("failed")) }.flow().toList()

    override suspend fun failures(organizationId: UUID, from: Instant, to: Instant, limit: Int): List<CheckoutFailure> =
        query(
            "SELECT left(coalesce(failure_reason, 'unknown'), 200) AS reason, count(*) AS n $inPeriod AND status IN ('COMPENSATING','COMPENSATED','MANUAL_INTERVENTION') " +
                "GROUP BY 1 ORDER BY n DESC, reason LIMIT :limit", organizationId, from, to,
        ).bind("limit", limit).map { r, _ -> CheckoutFailure(r.get("reason", String::class.java)!!, r.count("n")) }.flow().toList()

    override suspend fun awaitingPerson(organizationId: UUID): Long =
        db.sql("SELECT count(*) AS n FROM saga_instance WHERE org_id = :org AND status = 'MANUAL_INTERVENTION'").bind("org", organizationId).map { r, _ -> r.count("n") }.awaitOne()
}
