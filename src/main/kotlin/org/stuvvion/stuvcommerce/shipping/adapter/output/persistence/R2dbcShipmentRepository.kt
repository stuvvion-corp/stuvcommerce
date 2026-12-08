package org.stuvvion.stuvcommerce.shipping.adapter.output.persistence

import java.time.Instant
import java.util.UUID
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc
import org.stuvvion.stuvcommerce.shipping.api.ShippingAddress
import org.stuvvion.stuvcommerce.shipping.application.port.output.ShipmentRepository

class R2dbcShipmentRepository(private val db: DatabaseClient) : ShipmentRepository {

    override suspend fun createIfAbsent(org: UUID, ref: UUID, orderId: UUID, tracking: String, address: ShippingAddress, now: Instant): String {
        db.sql(
            "INSERT INTO shipping_shipment (id, org_id, ref, order_id, status, tracking, recipient, line1, city, postal_code, country, created_at) " +
                "VALUES (:id,:org,:ref,:o,'CREATED',:t,:rc,:l1,:c,:p,:co,:at) ON CONFLICT (org_id, ref) DO NOTHING",
        ).bind("id", UUID.randomUUID()).bind("org", org).bind("ref", ref).bind("o", orderId).bind("t", tracking).bind("rc", address.recipient).bind("l1", address.line1)
            .bind("c", address.city).bind("p", address.postalCode).bind("co", address.country).bind("at", now.utc()).fetch().awaitRowsUpdated()
        return db.sql("SELECT tracking FROM shipping_shipment WHERE org_id = :org AND ref = :ref").bind("org", org).bind("ref", ref)
            .map { r, _ -> r.get("tracking", String::class.java)!! }.awaitOne()
    }

    override suspend fun cancel(org: UUID, ref: UUID) {
        db.sql("UPDATE shipping_shipment SET status = 'CANCELLED' WHERE org_id = :org AND ref = :ref AND status = 'CREATED'").bind("org", org).bind("ref", ref).fetch().awaitRowsUpdated()
    }
}
