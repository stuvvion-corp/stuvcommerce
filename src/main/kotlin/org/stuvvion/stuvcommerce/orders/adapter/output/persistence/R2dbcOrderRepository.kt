package org.stuvvion.stuvcommerce.orders.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.orders.application.port.output.OrderRepository
import org.stuvvion.stuvcommerce.orders.domain.model.Order
import org.stuvvion.stuvcommerce.orders.domain.model.OrderLine
import org.stuvvion.stuvcommerce.orders.domain.model.OrderStatus
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcOrderRepository(private val db: DatabaseClient) : OrderRepository {

    override suspend fun insertIfAbsent(order: Order): Order {
        val n = db.sql(
            "INSERT INTO orders_order (id, org_id, ref, status, customer_email, currency, total_cents, cancel_reason, created_at, updated_at) " +
                "VALUES (:id,:org,:ref,:st,:em,:cur,:tot,NULL,:at,:at) ON CONFLICT (org_id, ref) DO NOTHING",
        ).bind("id", order.id).bind("org", order.organizationId).bind("ref", order.ref).bind("st", order.status.name).bind("em", order.customerEmail)
            .bind("cur", order.currency).bind("tot", order.totalCents).bind("at", order.createdAt.utc()).fetch().awaitRowsUpdated()
        if (n == 1L) order.lines.forEach { l ->
            db.sql("INSERT INTO orders_line (order_id, sku, name, quantity, unit_cents) VALUES (:o,:sku,:n,:q,:u)")
                .bind("o", order.id).bind("sku", l.sku).bind("n", l.name).bind("q", l.quantity).bind("u", l.unitCents).fetch().awaitRowsUpdated()
        }
        return findByRef(order.organizationId, order.ref)!!
    }

    override suspend fun findByRef(org: UUID, ref: UUID): Order? =
        db.sql("SELECT * FROM orders_order WHERE org_id = :org AND ref = :ref").bind("org", org).bind("ref", ref).map { r, _ -> r.toOrder() }.awaitOneOrNull()?.withLines()

    override suspend fun find(org: UUID, id: UUID): Order? =
        db.sql("SELECT * FROM orders_order WHERE org_id = :org AND id = :id").bind("org", org).bind("id", id).map { r, _ -> r.toOrder() }.awaitOneOrNull()?.withLines()

    override suspend fun list(org: UUID, limit: Int, before: Instant?): List<Order> =
        db.sql("SELECT * FROM orders_order WHERE org_id = :org AND (CAST(:before AS timestamptz) IS NULL OR created_at < :before) ORDER BY created_at DESC LIMIT :limit")
            .bind("org", org).bind("limit", limit).bindOrNull("before", before?.utc(), java.time.OffsetDateTime::class.java)
            .map { r, _ -> r.toOrder() }.flow().toList().map { it.withLines() }

    override suspend fun transition(org: UUID, ref: UUID, from: String, to: String, reason: String?, now: Instant): Boolean =
        db.sql("UPDATE orders_order SET status = :to, cancel_reason = :why, updated_at = :at WHERE org_id = :org AND ref = :ref AND status = :from")
            .bind("to", to).bindOrNull("why", reason, String::class.java).bind("at", now.utc()).bind("org", org).bind("ref", ref).bind("from", from)
            .fetch().awaitRowsUpdated() == 1L

    override suspend fun countSince(org: UUID, since: Instant): Long =
        db.sql("SELECT count(*) AS n FROM orders_order WHERE org_id = :org AND created_at >= :since AND status <> 'CANCELLED'")
            .bind("org", org).bind("since", since.utc()).map { r, _ -> r.get("n", java.lang.Long::class.java)!!.toLong() }.awaitOne()

    private suspend fun Order.withLines(): Order {
        val lines = db.sql("SELECT sku, name, quantity, unit_cents FROM orders_line WHERE order_id = :o ORDER BY sku").bind("o", id)
            .map { r, _ -> OrderLine(r.get("sku", String::class.java)!!, r.get("name", String::class.java)!!, r.get("quantity", java.lang.Integer::class.java)!!.toInt(), r.get("unit_cents", java.lang.Long::class.java)!!.toLong()) }
            .flow().toList()
        return copy(lines = lines)
    }

    private fun Readable.toOrder() = Order(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("ref", UUID::class.java)!!, OrderStatus.valueOf(get("status", String::class.java)!!),
        get("customer_email", String::class.java)!!, get("currency", String::class.java)!!.trim(), get("total_cents", java.lang.Long::class.java)!!.toLong(),
        get("cancel_reason", String::class.java), emptyList(), instant("created_at")!!, instant("updated_at")!!,
    )
}
