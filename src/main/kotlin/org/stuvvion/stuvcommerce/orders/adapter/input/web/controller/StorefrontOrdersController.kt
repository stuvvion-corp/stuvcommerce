package org.stuvvion.stuvcommerce.orders.adapter.input.web.controller

import java.time.Instant
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.stuvvion.stuvcommerce.customers.api.CustomersApi
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response.OrderPageResponse
import org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.orders.application.port.input.QueryOrders
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.CUSTOMER_TOKEN_HEADER
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.domain.UnauthenticatedException
import org.stuvvion.stuvcommerce.shipping.api.ShippingApi

/** Pedidos del comprador con sesión. Los que hizo como invitado no aparecen: el correo no está verificado. */
@RestController
@RequestMapping("/store/v1/customers/me/orders")
class StorefrontOrdersController(private val orders: QueryOrders, private val customers: CustomersApi, private val shipping: ShippingApi) {
    @GetMapping
    suspend fun list(
        auth: Authentication, @RequestHeader(CUSTOMER_TOKEN_HEADER, required = false) token: String?,
        @RequestParam(defaultValue = "20") limit: Int, @RequestParam(required = false) before: Instant?,
    ): OrderPageResponse {
        val customer = customers.authenticate(auth.organizationId(), token) ?: throw UnauthenticatedException("sign in required")
        val items = orders.listForCustomer(auth.organizationId(), customer.id, limit, before)
        val shipments = shipping.forOrders(auth.organizationId(), items.map { it.id })
        return OrderPageResponse(items.map { it.toResponse(shipments[it.id]) }, if (items.size == limit.coerceIn(1, 100)) items.last().createdAt else null)
    }
}
