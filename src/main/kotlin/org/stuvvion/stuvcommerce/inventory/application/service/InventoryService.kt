package org.stuvvion.stuvcommerce.inventory.application.service

import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.inventory.api.InventoryApi
import org.stuvvion.stuvcommerce.inventory.api.ReserveResult
import org.stuvvion.stuvcommerce.inventory.api.StockLine
import org.stuvvion.stuvcommerce.inventory.application.port.input.ManageStock
import org.stuvvion.stuvcommerce.inventory.application.port.input.StockLevel
import org.stuvvion.stuvcommerce.inventory.application.port.output.StockRepository
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException

class InventoryService(
    private val repo: StockRepository,
    private val tx: TransactionRunner,
    private val clock: Clock,
) : InventoryApi, ManageStock {

    private class Short(val sku: String) : RuntimeException(null, null, false, false)

    override suspend fun reserve(organizationId: UUID, ref: UUID, lines: List<StockLine>): ReserveResult {
        // Orden estable por SKU: dos reservas concurrentes bloquean filas en el mismo orden (sin interbloqueos).
        val ordered = lines.groupBy { it.sku }.map { (sku, ls) -> StockLine(sku, ls.sumOf { it.quantity }) }.sortedBy { it.sku }
        return try {
            tx.inTransaction { // todo o nada: si falta un SKU se revierte lo reservado de los anteriores
                ordered.forEach { if (!repo.reserveOne(organizationId, ref, it.sku, it.quantity, clock.instant())) throw Short(it.sku) }
            }
            ReserveResult.Reserved
        } catch (e: Short) { ReserveResult.Insufficient(e.sku) }
    }

    override suspend fun release(organizationId: UUID, ref: UUID) {
        tx.inTransaction { repo.reservedSkus(organizationId, ref).sorted().forEach { repo.releaseOne(organizationId, ref, it) } }
    }

    override suspend fun commit(organizationId: UUID, ref: UUID) {
        tx.inTransaction { repo.reservedSkus(organizationId, ref).sorted().forEach { repo.commitOne(organizationId, ref, it) } }
    }

    override suspend fun available(organizationId: UUID, skus: Collection<String>): Map<String, Long> =
        repo.findAll(organizationId, skus.toSet()).associate { it.sku to it.onHand - it.reserved }.let { found -> skus.toSet().associateWith { found[it] ?: 0L } }

    override suspend fun restock(organizationId: UUID, lines: List<StockLine>) = lines.sortedBy { it.sku }.forEach { repo.add(organizationId, it.sku, it.quantity) }

    override suspend fun setOnHand(organizationId: UUID, sku: String, onHand: Long): StockLevel {
        if (onHand < 0) throw InvalidInputException("onHand must not be negative")
        val key = sku.trim().uppercase()
        if (!repo.setOnHand(organizationId, key, onHand)) throw ConflictException("onHand cannot be lower than the reserved quantity")
        return get(organizationId, key)
    }

    override suspend fun get(organizationId: UUID, sku: String): StockLevel =
        repo.find(organizationId, sku.trim().uppercase()) ?: StockLevel(sku.trim().uppercase(), 0, 0)
}
