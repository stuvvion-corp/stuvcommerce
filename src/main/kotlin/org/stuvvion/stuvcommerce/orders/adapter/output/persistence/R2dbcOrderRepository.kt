package org.stuvvion.stuvcommerce.orders.adapter.output.persistence

import org.stuvvion.stuvcommerce.orders.application.port.output.SalesRow
import org.stuvvion.stuvcommerce.orders.domain.model.ProductSales
import java.time.LocalDate
import io.r2dbc.spi.Readable
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.orders.api.OrderCharges
import org.stuvvion.stuvcommerce.orders.application.port.output.OrderRepository
import org.stuvvion.stuvcommerce.orders.domain.model.Order
import org.stuvvion.stuvcommerce.orders.domain.model.OrderLine
import org.stuvvion.stuvcommerce.orders.domain.model.OrderStatus
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.domain.Tender
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcOrderRepository(private val db: DatabaseClient) : OrderRepository {

    override suspend fun insertIfAbsent(order: Order): Order {
        val n = db.sql(
            "INSERT INTO orders_order (id, org_id, ref, status, customer_email, currency, total_cents, cancel_reason, customer_id, discount_cents, discount_code, shipping_cents, shipping_method, gift_card_cents, tender, created_at, updated_at) " +
                    "VALUES (:id,:org,:ref,:st,:em,:cur,:tot,NULL,:cust,:dc,:dcode,:sc,:sm,:gc,:tender,:at,:at) ON CONFLICT (org_id, ref) DO NOTHING",
        ).bind("id", order.id).bind("org", order.organizationId).bind("ref", order.ref).bind("st", order.status.name).bind("em", order.customerEmail)
            .bind("cur", order.currency).bind("tot", order.totalCents).bindOrNull("cust", order.customerId, UUID::class.java).bind("at", order.createdAt.utc())
            .bind("gc", order.charges.giftCardCents).bindOrNull("tender", order.tender?.name, String::class.java).bind("dc", order.charges.discountCents).bindOrNull("dcode", order.charges.discountCode, String::class.java).bind("sc", order.charges.shippingCents).bindOrNull("sm", order.charges.shippingMethod, String::class.java).fetch().awaitRowsUpdated()
        if (n == 1L) order.lines.forEach { l ->
            db.sql("INSERT INTO orders_line (order_id, sku, name, quantity, unit_cents, vat_percent) VALUES (:o,:sku,:n,:q,:u,:vat)")
                .bind("o", order.id).bind("sku", l.sku).bind("n", l.name).bind("q", l.quantity).bind("u", l.unitCents).bindOrNull("vat", l.vatPercent, Int::class.javaObjectType).fetch().awaitRowsUpdated()
        }
        return findByRef(order.organizationId, order.ref)!!
    }

    override suspend fun findByRef(org: UUID, ref: UUID): Order? =
        db.sql("SELECT * FROM orders_order WHERE org_id = :org AND ref = :ref").bind("org", org).bind("ref", ref).map { r, _ -> r.toOrder() }.awaitOneOrNull()?.withLines()

    override suspend fun find(org: UUID, id: UUID): Order? =
        db.sql("SELECT * FROM orders_order WHERE org_id = :org AND id = :id").bind("org", org).bind("id", id).map { r, _ -> r.toOrder() }.awaitOneOrNull()?.withLines()

    override suspend fun list(org: UUID, limit: Int, before: Instant?, email: String?, customerId: UUID?): List<Order> =
        db.sql("SELECT * FROM orders_order WHERE org_id = :org AND (CAST(:before AS timestamptz) IS NULL OR created_at < :before) " +
                "AND (CAST(:em AS text) IS NULL OR customer_email = :em) AND (CAST(:cust AS uuid) IS NULL OR customer_id = :cust) ORDER BY created_at DESC LIMIT :limit")
            .bind("org", org).bind("limit", limit).bindOrNull("before", before?.utc(), java.time.OffsetDateTime::class.java)
            .bindOrNull("em", email, String::class.java).bindOrNull("cust", customerId, UUID::class.java)
            .map { r, _ -> r.toOrder() }.flow().toList().map { it.withLines() }

    override suspend fun transition(org: UUID, ref: UUID, from: String, to: String, reason: String?, now: Instant): Boolean =
        db.sql("UPDATE orders_order SET status = :to, cancel_reason = :why, updated_at = :at WHERE org_id = :org AND ref = :ref AND status = :from")
            .bind("to", to).bindOrNull("why", reason, String::class.java).bind("at", now.utc()).bind("org", org).bind("ref", ref).bind("from", from)
            .fetch().awaitRowsUpdated() == 1L

    override suspend fun salesByDay(org: UUID, since: Instant, zone: String): List<SalesRow> =
        db.sql(
            "SELECT (created_at AT TIME ZONE :zone)::date AS day, currency, status, count(*) AS n, sum(total_cents)::bigint AS total FROM orders_order " +
                "WHERE org_id = :org AND created_at >= :since AND status IN ('CONFIRMED','REFUNDED') GROUP BY 1, 2, 3 ORDER BY 1",
        ).bind("zone", zone).bind("org", org).bind("since", since.utc()).map { r, _ ->
            SalesRow(r.get("day", LocalDate::class.java)!!, r.get("currency", String::class.java)!!.trim(), OrderStatus.valueOf(r.get("status", String::class.java)!!),
                r.get("n", Long::class.javaObjectType)!!, r.get("total", Long::class.javaObjectType)!!)
        }.flow().toList()

    override suspend fun topProducts(org: UUID, since: Instant, currency: String, limit: Int): List<ProductSales> =
        db.sql(
            "SELECT l.sku, max(l.name) AS name, sum(l.quantity)::bigint AS units, sum(l.quantity * l.unit_cents)::bigint AS amount FROM orders_line l JOIN orders_order o ON o.id = l.order_id " +
                "WHERE o.org_id = :org AND o.created_at >= :since AND o.status = 'CONFIRMED' AND o.currency = :cur GROUP BY l.sku ORDER BY amount DESC, l.sku LIMIT :n",
        ).bind("org", org).bind("since", since.utc()).bind("cur", currency).bind("n", limit).map { r, _ ->
            ProductSales(r.get("sku", String::class.java)!!, r.get("name", String::class.java)!!, r.get("units", Long::class.javaObjectType)!!, r.get("amount", Long::class.javaObjectType)!!)
        }.flow().toList()

    override suspend fun countSince(org: UUID, since: Instant): Long =
        db.sql("SELECT count(*) AS n FROM orders_order WHERE org_id = :org AND created_at >= :since AND status <> 'CANCELLED'")
            .bind("org", org).bind("since", since.utc()).map { r, _ -> r.get("n", Long::class.javaObjectType)!! }.awaitOne()

    private suspend fun Order.withLines(): Order {
        val lines = db.sql("SELECT sku, name, quantity, unit_cents, vat_percent FROM orders_line WHERE order_id = :o ORDER BY sku").bind("o", id)
            .map { r, _ -> OrderLine(r.get("sku", String::class.java)!!, r.get("name", String::class.java)!!, r.get("quantity", Int::class.javaObjectType)!!, r.get("unit_cents", Long::class.javaObjectType)!!, r.get("vat_percent", Int::class.javaObjectType)) }
            .flow().toList()
        return copy(lines = lines)
    }

    private fun Readable.toOrder() = Order(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("ref", UUID::class.java)!!, OrderStatus.valueOf(get("status", String::class.java)!!),
        get("customer_email", String::class.java)!!, get("currency", String::class.java)!!.trim(), get("total_cents", Long::class.javaObjectType)!!,
        get("cancel_reason", String::class.java), emptyList(), instant("created_at")!!, instant("updated_at")!!, get("customer_id", UUID::class.java),
        OrderCharges(long("discount_cents")!!, get("discount_code", String::class.java), long("shipping_cents")!!, get("shipping_method", String::class.java), long("gift_card_cents")!!),
        get("tender", String::class.java)?.let(Tender::valueOf),
    )
}
