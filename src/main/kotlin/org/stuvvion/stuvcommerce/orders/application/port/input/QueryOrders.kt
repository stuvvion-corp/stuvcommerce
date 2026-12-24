package org.stuvvion.stuvcommerce.orders.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.orders.domain.model.Order
import org.stuvvion.stuvcommerce.orders.domain.model.SalesReport
import org.stuvvion.stuvcommerce.shipping.api.ShipmentUpdate

interface QueryOrders {
    /** Ventas de los últimos [days] días, contando hoy, con los días cortados en la zona [zone]. */
    suspend fun salesReport(organizationId: UUID, days: Int, zone: String): SalesReport
    suspend fun get(organizationId: UUID, id: UUID): Order
    suspend fun list(organizationId: UUID, limit: Int, before: java.time.Instant?, email: String? = null): List<Order>
    suspend fun listForCustomer(organizationId: UUID, customerId: UUID, limit: Int, before: java.time.Instant?): List<Order>
}

/** Lo que hace el comercio con un pedido pagado. */
interface ManageOrders {
    suspend fun updateShipment(organizationId: UUID, orderId: UUID, update: ShipmentUpdate): Order
    /** Devuelve todo el importe; con [restock], los productos vuelven a las existencias. */
    suspend fun refund(organizationId: UUID, orderId: UUID, restock: Boolean): Order
}
