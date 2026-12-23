package org.stuvvion.stuvcommerce.shipping.adapter.output.persistence

import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc
import org.stuvvion.stuvcommerce.shipping.api.ShipmentUpdate
import org.stuvvion.stuvcommerce.shipping.api.ShipmentView
import org.stuvvion.stuvcommerce.shipping.api.ShippingAddress
import org.stuvvion.stuvcommerce.shipping.application.port.output.ShipmentRepository

class R2dbcShipmentRepository(private val db: DatabaseClient) : ShipmentRepository {
    override suspend fun createIfAbsent(org: UUID, ref: UUID, orderId: UUID, address: ShippingAddress, now: Instant) {
        db.sql(
            "INSERT INTO shipping_shipment (id, org_id, ref, order_id, status, recipient, line1, city, postal_code, country, created_at) " +
                "VALUES (:id,:org,:ref,:o,'CREATED',:rc,:l1,:c,:p,:co,:at) ON CONFLICT (org_id, ref) DO NOTHING",
        ).bind("id", UUID.randomUUID()).bind("org", org).bind("ref", ref).bind("o", orderId).bind("rc", address.recipient).bind("l1", address.line1)
            .bind("c", address.city).bind("p", address.postalCode).bind("co", address.country).bind("at", now.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun cancel(org: UUID, ref: UUID) {
        db.sql("UPDATE shipping_shipment SET status = 'CANCELLED' WHERE org_id = :org AND ref = :ref AND status = 'CREATED'").bind("org", org).bind("ref", ref).fetch().awaitRowsUpdated()
    }

    override suspend fun update(org: UUID, ref: UUID, u: ShipmentUpdate, now: Instant): Boolean =
        db.sql(
            "UPDATE shipping_shipment SET status = CASE WHEN :done OR status = 'DELIVERED' THEN 'DELIVERED' ELSE 'SHIPPED' END, carrier = :c, tracking = :t, tracking_url = :u, " +
                "shipped_at = coalesce(shipped_at, :at), delivered_at = CASE WHEN :done THEN coalesce(delivered_at, :at) ELSE delivered_at END " +
                "WHERE org_id = :org AND ref = :ref AND status <> 'CANCELLED'",
        ).bind("done", u.delivered).bindOrNull("c", u.carrier, String::class.java).bindOrNull("t", u.tracking, String::class.java).bindOrNull("u", u.trackingUrl, String::class.java)
            .bind("at", now.utc()).bind("org", org).bind("ref", ref).fetch().awaitRowsUpdated() == 1L

    override suspend fun forOrders(org: UUID, orderIds: Collection<UUID>): Map<UUID, ShipmentView> {
        if (orderIds.isEmpty()) return emptyMap()
        return db.sql("SELECT * FROM shipping_shipment WHERE org_id = :org AND order_id = ANY(:ids)").bind("org", org).bind("ids", orderIds.toTypedArray()).map { r, _ ->
            fun s(n: String) = r.get(n, String::class.java)
            r.get("order_id", UUID::class.java)!! to ShipmentView(
                s("status")!!, s("carrier"), s("tracking"), s("tracking_url"), ShippingAddress(s("recipient")!!, s("line1")!!, s("city")!!, s("postal_code")!!, s("country")!!.trim()),
                r.instant("shipped_at"), r.instant("delivered_at"),
            )
        }.flow().toList().toMap()
    }
}
