package org.stuvvion.stuvcommerce.inventory.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.inventory.application.port.input.StockLevel

interface StockRepository {
    /** Reserva atómica y condicional (`on_hand - reserved >= qty`). false si no hay stock. Idempotente: si ya existía devuelve true sin tocar el stock. */
    suspend fun reserveOne(org: UUID, ref: UUID, sku: String, qty: Int, now: Instant): Boolean
    /** RESERVED→RELEASED y devuelve el stock; no hace nada si no estaba RESERVED. */
    suspend fun releaseOne(org: UUID, ref: UUID, sku: String): Boolean
    /** RESERVED→COMMITTED y descuenta de existencias. */
    suspend fun commitOne(org: UUID, ref: UUID, sku: String): Boolean
    suspend fun reservedSkus(org: UUID, ref: UUID): List<String>
    suspend fun setOnHand(org: UUID, sku: String, onHand: Long): Boolean
    suspend fun add(org: UUID, sku: String, qty: Int)
    suspend fun find(org: UUID, sku: String): StockLevel?
    suspend fun findAll(org: UUID, skus: Set<String>): List<StockLevel>
}
