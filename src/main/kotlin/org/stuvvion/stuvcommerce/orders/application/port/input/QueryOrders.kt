package org.stuvvion.stuvcommerce.orders.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.orders.domain.model.Order

interface QueryOrders {
    suspend fun get(organizationId: UUID, id: UUID): Order
    suspend fun list(organizationId: UUID, limit: Int, before: java.time.Instant?): List<Order>
}
