package org.stuvvion.stuvcommerce.stores

import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.test.runTest
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.outbox.api.EventTypes
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.stores.application.port.input.NewStore
import org.stuvvion.stuvcommerce.stores.application.port.input.StoreChanges
import org.stuvvion.stuvcommerce.stores.application.port.output.StoreRepository
import org.stuvvion.stuvcommerce.stores.application.service.StoreService
import org.stuvvion.stuvcommerce.stores.domain.model.Store
import org.stuvvion.stuvcommerce.stores.domain.model.StoreStatus
import org.stuvvion.stuvcommerce.support.ImmediateTx
import org.stuvvion.stuvcommerce.support.MutableClock
import org.stuvvion.stuvcommerce.support.ORG
import org.stuvvion.stuvcommerce.support.RecordingOutbox

class StoreServiceTest {
    private class Repo : StoreRepository {
        val rows = mutableListOf<Store>()
        override suspend fun insert(s: Store): Boolean {
            if (rows.any { it.organizationId == s.organizationId && it.code == s.code }) return false
            rows += s; return true
        }
        override suspend fun update(s: Store) { rows.replaceAll { if (it.id == s.id && it.organizationId == s.organizationId) s else it } }
        override suspend fun find(organizationId: UUID, id: UUID) = rows.firstOrNull { it.organizationId == organizationId && it.id == id }
        override suspend fun list(organizationId: UUID) = rows.filter { it.organizationId == organizationId }
        override suspend fun count(organizationId: UUID) = rows.count { it.organizationId == organizationId }.toLong()
    }

    private var ent = OrgEntitlements(true, null, null, storeLimit = 3)
    private val gate = object : EntitlementsGate { override suspend fun forOrganization(organizationId: UUID) = ent }
    private val repo = Repo()
    private val outbox = RecordingOutbox()
    private val clock = MutableClock()
    private val service = StoreService(repo, gate, outbox, ImmediateTx(), clock)
    private fun input(code: String = "Main-Store") = NewStore(code, " Tienda Principal ", "usd", "es-EC", "America/Guayaquil")

    @Test fun `creates an active store with normalized values and emits store created`() = runTest {
        val s = service.create(ORG, input())
        assertEquals("main-store", s.code)
        assertEquals("Tienda Principal", s.name)
        assertEquals("USD", s.defaultCurrency.code)
        assertEquals(StoreStatus.ACTIVE, s.status)
        val ev = outbox.events.single()
        assertEquals(EventTypes.STORE_CREATED, ev.type)
        assertEquals(s.id, ev.aggregate)
        assertFalse(ev.payload.contains("Tienda"))   // el evento no transporta textos libres
    }

    @Test fun `the store code is unique per organization but not across organizations`() = runTest {
        service.create(ORG, input("web"))
        assertFailsWith<ConflictException> { service.create(ORG, input("WEB")) }
        service.create(UUID.randomUUID(), input("web"))
    }

    @Test fun `rejects invalid code, currency, locale and timezone`() = runTest {
        assertFailsWith<InvalidInputException> { service.create(ORG, input("a")) }
        assertFailsWith<InvalidInputException> { service.create(ORG, input("bad code!")) }
        assertFailsWith<InvalidInputException> { service.create(ORG, input().copy(defaultCurrency = "US")) }
        assertFailsWith<InvalidInputException> { service.create(ORG, input().copy(defaultLocale = "spanish")) }
        assertFailsWith<InvalidInputException> { service.create(ORG, input().copy(timezone = "Mars/Olympus")) }
        assertEquals(0, repo.rows.size)
    }

    @Test fun `display currencies are checked and dropped when the store currency changes`() = runTest {
        val s = service.create(ORG, input())
        fun rates(vararg r: Pair<String, String>) = StoreChanges(null, null, null, null, null, r.associate { it.first to it.second.toBigDecimal() })
        assertEquals(mapOf("EUR" to "0.92".toBigDecimal()), service.update(ORG, s.id, rates("eur" to "0.920")).displayRates)
        assertFailsWith<InvalidInputException> { service.update(ORG, s.id, rates("USD" to "1")) }
        assertFailsWith<InvalidInputException> { service.update(ORG, s.id, rates("EUR" to "0")) }
        assertEquals(emptyMap(), service.update(ORG, s.id, StoreChanges(null, "EUR", null, null, null)).displayRates)
    }

    @Test fun `the subscription limits the number of stores`() = runTest {
        ent = ent.copy(storeLimit = 1)
        service.create(ORG, input("one"))
        assertFailsWith<EntitlementException> { service.create(ORG, input("two")) }
    }

    @Test fun `an inactive subscription cannot create stores`() = runTest {
        ent = OrgEntitlements.NONE
        assertFailsWith<EntitlementException> { service.create(ORG, input()) }
    }

    @Test fun `update changes only what is sent and keeps the code`() = runTest {
        val s = service.create(ORG, input())
        clock.advance(java.time.Duration.ofMinutes(5))
        val u = service.update(ORG, s.id, StoreChanges(name = null, defaultCurrency = null, defaultLocale = "en-US", timezone = null, active = false))
        assertEquals(s.code, u.code); assertEquals(s.name, u.name); assertEquals("en-US", u.defaultLocale)
        assertEquals(StoreStatus.INACTIVE, u.status)
        assertEquals(clock.instant(), u.updatedAt)
        assertEquals(EventTypes.STORE_UPDATED, outbox.events.last().type)
    }

    @Test fun `an update without changes writes nothing`() = runTest {
        val s = service.create(ORG, input())
        val same = service.update(ORG, s.id, StoreChanges(null, null, null, null, active = true))
        assertSame(s, same)
        assertEquals(1, outbox.events.size)
    }

    @Test fun `another organization can neither read nor update the store`() = runTest {
        val s = service.create(ORG, input())
        val other = UUID.randomUUID()
        assertFailsWith<NotFoundException> { service.get(other, s.id) }
        assertFailsWith<NotFoundException> { service.update(other, s.id, StoreChanges("x", null, null, null, false)) }
        assertNull(service.find(other, s.id))
        assertEquals(StoreStatus.ACTIVE, service.get(ORG, s.id).status)
    }
}
