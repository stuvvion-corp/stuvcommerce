package org.stuvvion.stuvcommerce.shipping.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.shipping.api.ShipmentUpdate
import org.stuvvion.stuvcommerce.shipping.api.ShipmentView
import org.stuvvion.stuvcommerce.shipping.api.ShippingAddress
import org.stuvvion.stuvcommerce.shipping.domain.model.ShippingRate

interface ShipmentRepository {
    /** INSERT … ON CONFLICT (org, ref) DO NOTHING. */
    suspend fun createIfAbsent(org: UUID, ref: UUID, orderId: UUID, address: ShippingAddress, now: Instant)
    suspend fun cancel(org: UUID, ref: UUID)
    /** false si no existe o está anulado. Nunca retrocede de entregado a enviado. */
    suspend fun update(org: UUID, ref: UUID, u: ShipmentUpdate, now: Instant): Boolean
    suspend fun forOrders(org: UUID, orderIds: Collection<UUID>): Map<UUID, ShipmentView>
}

interface ShippingRateRepository {
    suspend fun list(org: UUID): List<ShippingRate>
    suspend fun insert(r: ShippingRate)
    suspend fun update(r: ShippingRate)
}
