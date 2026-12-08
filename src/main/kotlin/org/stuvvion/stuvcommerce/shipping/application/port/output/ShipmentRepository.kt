package org.stuvvion.stuvcommerce.shipping.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.shipping.api.ShippingAddress

interface ShipmentRepository {
    /** INSERT … ON CONFLICT (org, ref) DO NOTHING; devuelve el tracking vigente. */
    suspend fun createIfAbsent(org: UUID, ref: UUID, orderId: UUID, tracking: String, address: ShippingAddress, now: Instant): String
    suspend fun cancel(org: UUID, ref: UUID)
}
