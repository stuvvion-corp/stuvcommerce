package org.stuvvion.stuvcommerce.stores

import java.time.Clock
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Tag
import org.springframework.r2dbc.connection.R2dbcTransactionManager
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.transaction.reactive.TransactionalOperator
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.outbox.adapter.output.persistence.R2dbcOutboxRepository
import org.stuvvion.stuvcommerce.outbox.application.port.output.EventPublisher
import org.stuvvion.stuvcommerce.outbox.application.service.OutboxService
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.R2dbcTransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.storefront.adapter.output.persistence.R2dbcStoreKeyRepository
import org.stuvvion.stuvcommerce.storefront.api.ResolvedStoreKey
import org.stuvvion.stuvcommerce.storefront.application.service.StoreKeyService
import org.stuvvion.stuvcommerce.stores.adapter.output.persistence.R2dbcStoreRepository
import org.stuvvion.stuvcommerce.stores.application.port.input.NewStore
import org.stuvvion.stuvcommerce.stores.application.port.input.StoreChanges
import org.stuvvion.stuvcommerce.stores.application.service.StoreService
import org.stuvvion.stuvcommerce.support.TestDatabase

/** Contra PostgreSQL REAL: migración V2, unicidad por organización, aislamiento entre tenants, outbox transaccional y claves por tienda. */
@Tag("integration")
class StoresIT {
    private val dbh = TestDatabase.start().migrate()
    private val db = DatabaseClient.create(dbh.connectionFactory)
    private val tx = R2dbcTransactionRunner(TransactionalOperator.create(R2dbcTransactionManager(dbh.connectionFactory)))
    private val outbox = OutboxService(R2dbcOutboxRepository(db), object : EventPublisher { override suspend fun publish(event: org.stuvvion.stuvcommerce.outbox.domain.model.OutboxEvent) {} }, tx, Clock.systemUTC())
    private var limit: Long? = 2
    private val gate = object : EntitlementsGate { override suspend fun forOrganization(organizationId: UUID) = OrgEntitlements(true, null, null, limit) }
    private val stores = StoreService(R2dbcStoreRepository(db), gate, outbox, tx, Clock.systemUTC())
    private val keys = StoreKeyService(R2dbcStoreKeyRepository(db), stores, Clock.systemUTC())
    private val orgA = UUID.randomUUID()
    private val orgB = UUID.randomUUID()
    private fun input(code: String) = NewStore(code, "Tienda $code", "USD", "es-EC", "America/Guayaquil")
    private suspend fun outboxCount(org: UUID, type: String) =
        db.sql("SELECT count(*) AS n FROM outbox_event WHERE org_id = :o AND type = :t").bind("o", org).bind("t", type).map { r, _ -> r.get("n", Long::class.javaObjectType)!! }.awaitOne()

    @Test fun `stores persist and are isolated per organization`() = runBlocking<Unit> {
        val a = stores.create(orgA, input("web"))
        val b = stores.create(orgB, input("web"))            // mismo código, otra organización
        assertEquals(listOf(a.id), stores.list(orgA).map { it.id })
        assertEquals(listOf(b.id), stores.list(orgB).map { it.id })
        assertFailsWith<NotFoundException> { stores.get(orgB, a.id) }
        assertEquals(a, stores.get(orgA, a.id))
    }

    @Test fun `duplicate code is a conflict and leaves no event behind`() = runBlocking<Unit> {
        stores.create(orgA, input("web"))
        assertFailsWith<ConflictException> { stores.create(orgA, input("web")) }
        assertEquals(1, outboxCount(orgA, "store.created"))
    }

    @Test fun `the plan limit is enforced`() = runBlocking<Unit> {
        stores.create(orgA, input("one")); stores.create(orgA, input("two"))
        assertFailsWith<EntitlementException> { stores.create(orgA, input("three")) }
        assertEquals(2, stores.list(orgA).size)
    }

    @Test fun `updates are persisted with an event in the same transaction`() = runBlocking<Unit> {
        val s = stores.create(orgA, input("web"))
        stores.update(orgA, s.id, StoreChanges("Nueva", "EUR", "en-US", "Europe/Madrid", false, mapOf("USD" to "1.08".toBigDecimal())))
        val r = stores.get(orgA, s.id)
        assertEquals("Nueva", r.name); assertEquals("EUR", r.defaultCurrency.code); assertEquals("Europe/Madrid", r.timezone); assertEquals(false, r.active)
        assertEquals(1, outboxCount(orgA, "store.updated"))
    }

    @Test fun `store-bound keys resolve to their store and stop when the store is deactivated`() = runBlocking<Unit> {
        val s = stores.create(orgA, input("web"))
        val bound = keys.create(orgA, "web", s.id)
        val legacy = keys.create(orgA, "legacy")
        assertEquals(ResolvedStoreKey(orgA, s.id), keys.resolve(bound.rawKey))
        assertEquals(ResolvedStoreKey(orgA, null), keys.resolve(legacy.rawKey))
        assertFailsWith<NotFoundException> { keys.create(orgB, "steal", s.id) }
        stores.update(orgA, s.id, StoreChanges(null, null, null, null, active = false))
        assertNull(keys.resolve(bound.rawKey))
        assertNotNull(keys.resolve(legacy.rawKey))
    }
}
