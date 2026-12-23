package org.stuvvion.stuvcommerce.orders.adapter.input.web.controller

import java.time.Instant
import java.util.UUID
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.request.RefundRequest
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.request.ShipmentRequest
import org.stuvvion.stuvcommerce.orders.application.port.input.ManageOrders
import org.stuvvion.stuvcommerce.orders.domain.model.Order
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner
import org.stuvvion.stuvcommerce.shipping.api.ShippingApi
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response.OrderPageResponse
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response.OrderResponse
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.orders.application.port.input.QueryOrders
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId

@RestController
@RequestMapping("/api/v1/admin/orders")
class AdminOrdersController(private val orders: QueryOrders, private val manage: ManageOrders, private val shipping: ShippingApi) {
    @GetMapping
    suspend fun list(
        auth: Authentication, @RequestParam(defaultValue = "50") limit: Int, @RequestParam(required = false) before: Instant?, @RequestParam(required = false) email: String?,
    ): OrderPageResponse {
        val items = orders.list(auth.organizationId(), limit, before, email)
        val shipments = shipping.forOrders(auth.organizationId(), items.map { it.id })
        return OrderPageResponse(items.map { it.toResponse(shipments[it.id]) }, if (items.size == limit.coerceIn(1, 200)) items.last().createdAt else null)
    }

    @GetMapping("/{id}")
    suspend fun get(auth: Authentication, @PathVariable id: UUID): OrderResponse = orders.get(auth.organizationId(), id).withShipment()

    /** Marca el pedido como enviado o entregado y guarda la guía. */
    @PutMapping("/{id}/shipment")
    suspend fun ship(auth: Authentication, @PathVariable id: UUID, @RequestBody body: ShipmentRequest): OrderResponse {
        auth.requireOwner()
        return manage.updateShipment(auth.organizationId(), id, body.toUpdate()).withShipment()
    }

    /** Devuelve todo el importe al comprador. Si la pasarela no lo confirma responde 409 y se puede repetir sin devolver dos veces. */
    @PostMapping("/{id}/refund")
    suspend fun refund(auth: Authentication, @PathVariable id: UUID, @RequestBody(required = false) body: RefundRequest?): OrderResponse {
        auth.requireOwner()
        return manage.refund(auth.organizationId(), id, body?.restock ?: false).withShipment()
    }

    private suspend fun Order.withShipment() = toResponse(shipping.forOrders(organizationId, listOf(id))[id])
}
