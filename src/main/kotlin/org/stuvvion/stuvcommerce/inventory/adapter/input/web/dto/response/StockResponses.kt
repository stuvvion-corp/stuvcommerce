package org.stuvvion.stuvcommerce.inventory.adapter.input.web.dto.response

import org.stuvvion.stuvcommerce.inventory.application.port.input.StockLevel

data class StockResponse(val sku: String, val onHand: Long, val reserved: Long, val available: Long)
fun StockLevel.toResponse() = StockResponse(sku, onHand, reserved, available)
