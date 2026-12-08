package org.stuvvion.stuvcommerce.inventory.application.port.input

import java.util.UUID

data class StockLevel(val sku: String, val onHand: Long, val reserved: Long) {
    val available: Long
        get() = onHand - reserved
}

interface ManageStock {
    suspend fun setOnHand(organizationId: UUID, sku: String, onHand: Long): StockLevel
    suspend fun get(organizationId: UUID, sku: String): StockLevel
}
