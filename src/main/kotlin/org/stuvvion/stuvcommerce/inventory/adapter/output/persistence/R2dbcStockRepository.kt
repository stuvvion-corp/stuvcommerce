package org.stuvvion.stuvcommerce.inventory.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.inventory.application.port.input.StockLevel
import org.stuvvion.stuvcommerce.inventory.application.port.output.StockRepository
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcStockRepository(private val db: DatabaseClient) : StockRepository {

    override suspend fun reserveOne(org: UUID, ref: UUID, sku: String, qty: Int, now: Instant): Boolean {
        // 1) La reserva se registra primero: si ya existía (reintento) no se vuelve a descontar.
        val inserted = db.sql(
            "INSERT INTO inventory_reservation (org_id, ref, sku, quantity, status, created_at) VALUES (:org,:ref,:sku,:q,'RESERVED',:at) ON CONFLICT DO NOTHING",
        ).bind("org", org).bind("ref", ref).bind("sku", sku).bind("q", qty).bind("at", now.utc()).fetch().awaitRowsUpdated()
        if (inserted == 0L) return true
        // 2) Reserva condicional atómica; la restricción CHECK de la tabla es la última barrera contra la sobreventa.
        val ok = db.sql("UPDATE inventory_stock SET reserved = reserved + :q WHERE org_id = :org AND sku = :sku AND on_hand - reserved >= :q")
            .bind("q", qty.toLong()).bind("org", org).bind("sku", sku).fetch().awaitRowsUpdated()
        return ok == 1L // si es false, el llamador revierte la transacción (incluida la fila del paso 1)
    }

    override suspend fun releaseOne(org: UUID, ref: UUID, sku: String): Boolean {
        val q = qtyIfReserved(org, ref, sku, "RELEASED") ?: return false
        db.sql("UPDATE inventory_stock SET reserved = reserved - :q WHERE org_id = :org AND sku = :sku").bind("q", q.toLong()).bind("org", org).bind("sku", sku).fetch().awaitRowsUpdated()
        return true
    }

    override suspend fun commitOne(org: UUID, ref: UUID, sku: String): Boolean {
        val q = qtyIfReserved(org, ref, sku, "COMMITTED") ?: return false
        db.sql("UPDATE inventory_stock SET reserved = reserved - :q, on_hand = on_hand - :q WHERE org_id = :org AND sku = :sku")
            .bind("q", q.toLong()).bind("org", org).bind("sku", sku).fetch().awaitRowsUpdated()
        return true
    }

    /** Transición atómica RESERVED→[to] devolviendo la cantidad; null si ya no estaba RESERVED (idempotencia). */
    private suspend fun qtyIfReserved(org: UUID, ref: UUID, sku: String, to: String): Int? =
        db.sql("UPDATE inventory_reservation SET status = '$to' WHERE org_id = :org AND ref = :ref AND sku = :sku AND status = 'RESERVED' RETURNING quantity")
            .bind("org", org).bind("ref", ref).bind("sku", sku).map { r, _ -> r.get("quantity", Int::class.javaObjectType)!! }.awaitOneOrNull()

    override suspend fun reservedSkus(org: UUID, ref: UUID): List<String> =
        db.sql("SELECT sku FROM inventory_reservation WHERE org_id = :org AND ref = :ref AND status = 'RESERVED'")
            .bind("org", org).bind("ref", ref).map { r, _ -> r.get("sku", String::class.java)!! }.flow().toList()

    override suspend fun setOnHand(org: UUID, sku: String, onHand: Long): Boolean {
        val n = db.sql(
            "INSERT INTO inventory_stock (org_id, sku, on_hand, reserved) VALUES (:org,:sku,:n,0) " +
                    "ON CONFLICT (org_id, sku) DO UPDATE SET on_hand = :n WHERE inventory_stock.reserved <= :n",
        ).bind("org", org).bind("sku", sku).bind("n", onHand).fetch().awaitRowsUpdated()
        return n == 1L
    }

    override suspend fun find(org: UUID, sku: String): StockLevel? =
        db.sql("SELECT sku, on_hand, reserved FROM inventory_stock WHERE org_id = :org AND sku = :sku").bind("org", org).bind("sku", sku)
            .map { r, _ -> r.toLevel() }.awaitOneOrNull()

    override suspend fun findAll(org: UUID, skus: Set<String>): List<StockLevel> =
        if (skus.isEmpty()) emptyList()
        else db.sql("SELECT sku, on_hand, reserved FROM inventory_stock WHERE org_id = :org AND sku = ANY(:skus)").bind("org", org).bind("skus", skus.toTypedArray())
            .map { r, _ -> r.toLevel() }.flow().toList()

    override suspend fun add(org: UUID, sku: String, qty: Int) {
        db.sql("UPDATE inventory_stock SET on_hand = on_hand + :q WHERE org_id = :org AND sku = :sku").bind("q", qty.toLong()).bind("org", org).bind("sku", sku).fetch().awaitRowsUpdated()
    }

    private fun Readable.toLevel() = StockLevel(get("sku", String::class.java)!!, long("on_hand")!!, long("reserved")!!)
}
