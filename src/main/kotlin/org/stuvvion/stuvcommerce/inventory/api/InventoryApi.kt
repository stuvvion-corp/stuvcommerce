package org.stuvvion.stuvcommerce.inventory.api

import java.util.UUID

data class StockLine(val sku: String, val quantity: Int)

sealed interface ReserveResult {
    data object Reserved : ReserveResult
    data class Insufficient(val sku: String) : ReserveResult
}

/** Todas las operaciones son idempotentes por (organización, ref): repetirlas no cambia el stock dos veces. */
interface InventoryApi {
    suspend fun reserve(organizationId: UUID, ref: UUID, lines: List<StockLine>): ReserveResult
    suspend fun release(organizationId: UUID, ref: UUID)
    suspend fun commit(organizationId: UUID, ref: UUID)
    /** Unidades libres (existencias menos reservas) por SKU. Un SKU sin existencias registradas vale 0. */
    suspend fun available(organizationId: UUID, skus: Collection<String>): Map<String, Long>
    /** Devuelve unidades vendidas a las existencias (reembolso con devolución). NO es idempotente: se llama en la transacción que cambia el pedido. */
    suspend fun restock(organizationId: UUID, lines: List<StockLine>)
}
