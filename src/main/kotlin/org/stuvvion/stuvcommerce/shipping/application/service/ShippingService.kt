package org.stuvvion.stuvcommerce.shipping.application.service

import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.shipping.api.ShippingAddress
import org.stuvvion.stuvcommerce.shipping.api.ShippingApi
import org.stuvvion.stuvcommerce.shipping.application.port.output.ShipmentRepository

/** Registra el envío internamente. La integración con un transportista real se añadiría como otro puerto de salida. */
class ShippingService(private val repo: ShipmentRepository, private val clock: Clock) : ShippingApi {
    override suspend fun create(organizationId: UUID, ref: UUID, orderId: UUID, address: ShippingAddress): String =
        repo.createIfAbsent(organizationId, ref, orderId, "STV-" + UUID.randomUUID().toString().take(12).uppercase(), address, clock.instant())

    override suspend fun cancel(organizationId: UUID, ref: UUID) = repo.cancel(organizationId, ref)
}
