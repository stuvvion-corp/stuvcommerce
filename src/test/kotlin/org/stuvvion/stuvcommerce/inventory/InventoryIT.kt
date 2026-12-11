package org.stuvvion.stuvcommerce.inventory

import io.r2dbc.spi.ConnectionFactories
import io.r2dbc.spi.ConnectionFactoryOptions
import java.time.Clock
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Tag
import org.springframework.r2dbc.connection.R2dbcTransactionManager
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.transaction.reactive.TransactionalOperator
import org.stuvvion.stuvcommerce.inventory.adapter.output.persistence.R2dbcStockRepository
import org.stuvvion.stuvcommerce.inventory.api.ReserveResult
import org.stuvvion.stuvcommerce.inventory.api.StockLine
import org.stuvvion.stuvcommerce.inventory.application.service.InventoryService
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.R2dbcTransactionRunner
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

/** Requiere Docker: ./gradlew integrationTest. Demuestra contra PostgreSQL REAL que el stock no se sobrevende ni se descuenta dos veces. */
@Tag("integration")
class InventoryIT {
    private val pg = PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine")).apply { start() }
    private val org = UUID.randomUUID()
    private val service: InventoryService

    init {
        Flyway.configure().dataSource(pg.jdbcUrl, pg.username, pg.password).load().migrate()
        val cf = ConnectionFactories.get(
            ConnectionFactoryOptions.builder().option(ConnectionFactoryOptions.DRIVER, "postgresql").option(ConnectionFactoryOptions.HOST, pg.host)
                .option(ConnectionFactoryOptions.PORT, pg.firstMappedPort).option(ConnectionFactoryOptions.DATABASE, pg.databaseName)
                .option(ConnectionFactoryOptions.USER, pg.username).option(ConnectionFactoryOptions.PASSWORD, pg.password).build(),
        )
        val tx = R2dbcTransactionRunner(TransactionalOperator.create(R2dbcTransactionManager(cf)))
        service = InventoryService(R2dbcStockRepository(DatabaseClient.create(cf)), tx, Clock.systemUTC())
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
