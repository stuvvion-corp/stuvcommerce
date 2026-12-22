package org.stuvvion.stuvcommerce.orders.adapter.input.web.controller

import java.time.Instant
import java.util.UUID
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response.OrderPageResponse
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response.OrderResponse
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.orders.application.port.input.QueryOrders
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId

@RestController
@RequestMapping("/api/v1/admin/orders")
class AdminOrdersController(private val orders: QueryOrders) {
    @GetMapping
    suspend fun list(
        auth: Authentication, @RequestParam(defaultValue = "50") limit: Int, @RequestParam(required = false) before: Instant?, @RequestParam(required = false) email: String?,
    ): OrderPageResponse {
        val items = orders.list(auth.organizationId(), limit, before, email)
        return OrderPageResponse(items.map { it.toResponse() }, if (items.size == limit.coerceIn(1, 200)) items.last().createdAt else null)
    }

    @GetMapping("/{id}")
    suspend fun get(auth: Authentication, @PathVariable id: UUID): OrderResponse = orders.get(auth.organizationId(), id).toResponse()
}
