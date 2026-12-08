package org.stuvvion.stuvcommerce.inventory.adapter.input.web.controller

import jakarta.validation.Valid
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.inventory.adapter.input.web.dto.request.SetStockRequest
import org.stuvvion.stuvcommerce.inventory.adapter.input.web.dto.response.StockResponse
import org.stuvvion.stuvcommerce.inventory.adapter.input.web.dto.response.toResponse
import org.stuvvion.stuvcommerce.inventory.application.port.input.ManageStock
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

@RestController
@RequestMapping("/api/v1/admin/stock")
class AdminStockController(private val stock: ManageStock) {
    @GetMapping("/{sku}")
    suspend fun get(auth: Authentication, @PathVariable sku: String): StockResponse = stock.get(auth.organizationId(), sku).toResponse()

    @PutMapping("/{sku}")
    suspend fun set(auth: Authentication, @PathVariable sku: String, @Valid @RequestBody body: SetStockRequest): StockResponse {
        auth.requireOwner()
        return stock.setOnHand(auth.organizationId(), sku, body.onHand).toResponse()
    }
}
