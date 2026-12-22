package org.stuvvion.stuvcommerce.observability.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.observability.application.port.output.RequestLogRepository
import org.stuvvion.stuvcommerce.observability.domain.model.ApiHealth
import org.stuvvion.stuvcommerce.observability.domain.model.RecordedRequest
import org.stuvvion.stuvcommerce.observability.domain.model.RequestLog
import org.stuvvion.stuvcommerce.observability.domain.model.RouteStats
import org.stuvvion.stuvcommerce.observability.domain.model.StatusRange
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcRequestLogRepository(private val db: DatabaseClient) : RequestLogRepository {

    /** Una sola sentencia por lote: cada columna viaja como un array. */
    override suspend fun insert(logs: List<RequestLog>) {
        db.sql(
            "INSERT INTO observability_request (org_id, request_id, method, route, status, duration_ms, error_code, user_agent, created_at) " +
                "SELECT * FROM unnest(CAST(:org AS uuid[]), CAST(:rid AS uuid[]), CAST(:m AS text[]), CAST(:r AS text[]), CAST(:st AS int[]), CAST(:d AS int[]), " +
                "CAST(:e AS text[]), CAST(:ua AS text[]), CAST(:at AS timestamptz[]))",
        ).bind("org", Array(logs.size) { logs[it].organizationId }).bind("rid", Array(logs.size) { logs[it].requestId }).bind("m", Array(logs.size) { logs[it].method })
            .bind("r", Array(logs.size) { logs[it].route }).bind("st", Array(logs.size) { logs[it].status }).bind("d", Array(logs.size) { logs[it].durationMs })
            .bind("e", Array(logs.size) { logs[it].errorCode }).bind("ua", Array(logs.size) { logs[it].userAgent }).bind("at", Array<OffsetDateTime>(logs.size) { logs[it].createdAt.utc() })
            .fetch().awaitRowsUpdated()
    }

    override suspend fun health(org: UUID, from: Instant, to: Instant, routes: Int): ApiHealth {
        val inPeriod = "FROM observability_request WHERE org_id = :org AND created_at >= :from AND created_at < :to"
        fun query(sql: String) = db.sql(sql).bind("org", org).bind("from", from.utc()).bind("to", to.utc())
        val top = query("SELECT method, route, count(*) AS n, count(*) FILTER (WHERE status >= 400) AS errors, ${percentile(0.95)} AS p95 $inPeriod GROUP BY method, route ORDER BY n DESC, route LIMIT :limit")
            .bind("limit", routes).map { r, _ -> RouteStats(r.text("method")!!, r.text("route")!!, r.count("n"), r.count("errors"), r.count("p95")) }.flow().toList()
        return query(
            "SELECT count(*) AS n, count(*) FILTER (WHERE status BETWEEN 400 AND 499) AS e4, count(*) FILTER (WHERE status >= 500) AS e5, " +
                "${percentile(0.5)} AS p50, ${percentile(0.95)} AS p95 $inPeriod",
        ).map { r, _ -> ApiHealth(r.count("n"), r.count("e4"), r.count("e5"), r.count("p50"), r.count("p95"), top) }.awaitOne()
    }

    override suspend fun list(org: UUID, from: Instant, status: StatusRange?, before: Long?, limit: Int): List<RecordedRequest> =
        db.sql(
            "SELECT * FROM observability_request WHERE org_id = :org AND created_at >= :from AND status BETWEEN :min AND :max AND id < :before ORDER BY id DESC LIMIT :limit",
        ).bind("org", org).bind("from", from.utc()).bind("min", status?.from ?: 0).bind("max", status?.to ?: 999).bind("before", before ?: Long.MAX_VALUE).bind("limit", limit)
            .map { r, _ ->
                RecordedRequest(
                    r.count("id"),
                    RequestLog(
                        org, r.get("request_id", UUID::class.java)!!, r.text("method")!!, r.text("route")!!, r.count("status").toInt(), r.count("duration_ms").toInt(),
                        r.text("error_code"), r.text("user_agent"), r.instant("created_at")!!,
                    ),
                )
            }.flow().toList()

    override suspend fun prune(before: Instant) {
        do {
            val n = db.sql("DELETE FROM observability_request WHERE id IN (SELECT id FROM observability_request WHERE created_at < :before LIMIT $BATCH)")
                .bind("before", before.utc()).fetch().awaitRowsUpdated()
        } while (n == BATCH)
    }

    private fun percentile(p: Double) = "CAST(percentile_cont($p) WITHIN GROUP (ORDER BY duration_ms) AS bigint)"
    private fun Readable.count(name: String) = long(name) ?: 0
    private fun Readable.text(name: String) = get(name, String::class.java)

    private companion object { const val BATCH = 10_000L }
}
