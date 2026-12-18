package org.stuvvion.stuvcommerce.inventory

import java.time.Clock
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Tag
import org.springframework.r2dbc.connection.R2dbcTransactionManager
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.transaction.reactive.TransactionalOperator
import org.stuvvion.stuvcommerce.inventory.adapter.output.persistence.R2dbcStockRepository
import org.stuvvion.stuvcommerce.inventory.api.ReserveResult
import org.stuvvion.stuvcommerce.inventory.api.StockLine
import org.stuvvion.stuvcommerce.inventory.application.service.InventoryService
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.R2dbcTransactionRunner
import org.stuvvion.stuvcommerce.support.TestDatabase

/** ./gradlew integrationTest (Docker, o IT_JDBC_URL: ver TestDatabase). Demuestra contra PostgreSQL REAL que el stock no se sobrevende ni se descuenta dos veces. */
@Tag("integration")
class InventoryIT {
    private val org = UUID.randomUUID()
    private val service: InventoryService

    init {
        val dbh = TestDatabase.start().migrate()
        val tx = R2dbcTransactionRunner(TransactionalOperator.create(R2dbcTransactionManager(dbh.connectionFactory)))
        service = InventoryService(R2dbcStockRepository(DatabaseClient.create(dbh.connectionFactory)), tx, Clock.systemUTC())
    }

    @Test fun `concurrent reservations never oversell`() = runBlocking {
        service.setOnHand(org, "SKU-1", 5)
        val results = (1..20).map { async { service.reserve(org, UUID.randomUUID(), listOf(StockLine("SKU-1", 1))) } }.awaitAll()
        assertEquals(5, results.count { it is ReserveResult.Reserved })
        assertEquals(0, service.get(org, "SKU-1").available)
    }

    @Test fun `reserving the same ref twice does not deduct twice`() = runBlocking {
        service.setOnHand(org, "SKU-2", 10)
        val ref = UUID.randomUUID()
        repeat(3) { assertIs<ReserveResult.Reserved>(service.reserve(org, ref, listOf(StockLine("SKU-2", 4)))) }
        assertEquals(6, service.get(org, "SKU-2").available)
    }

    @Test fun `a multi-line reservation is all or nothing`() = runBlocking {
        service.setOnHand(org, "SKU-3", 5); service.setOnHand(org, "SKU-4", 0)
        val r = service.reserve(org, UUID.randomUUID(), listOf(StockLine("SKU-3", 2), StockLine("SKU-4", 1)))
        assertEquals(ReserveResult.Insufficient("SKU-4"), r)
        assertEquals(5, service.get(org, "SKU-3").available)   // SKU-3 se revirtió
    }

    @Test fun `release and commit are idempotent`() = runBlocking {
        service.setOnHand(org, "SKU-5", 10)
        val a = UUID.randomUUID(); val b = UUID.randomUUID()
        service.reserve(org, a, listOf(StockLine("SKU-5", 3))); service.reserve(org, b, listOf(StockLine("SKU-5", 2)))
        repeat(2) { service.release(org, a) }
        repeat(2) { service.commit(org, b) }
        val lvl = service.get(org, "SKU-5")
        assertEquals(8, lvl.onHand); assertEquals(0, lvl.reserved)
    }
}
