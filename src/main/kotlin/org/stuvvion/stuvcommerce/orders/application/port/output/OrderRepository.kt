package org.stuvvion.stuvcommerce.orders.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.orders.domain.model.Order

interface OrderRepository {
    /** INSERT … ON CONFLICT (org, ref) DO NOTHING; devuelve el pedido existente o el nuevo. */
    suspend fun insertIfAbsent(order: Order): Order
    suspend fun findByRef(org: UUID, ref: UUID): Order?
    suspend fun find(org: UUID, id: UUID): Order?
    suspend fun list(org: UUID, limit: Int, before: Instant?, email: String? = null, customerId: UUID? = null): List<Order>
    suspend fun transition(org: UUID, ref: UUID, from: String, to: String, reason: String?, now: Instant): Boolean
    suspend fun countSince(org: UUID, since: Instant): Long
}
