package org.stuvvion.stuvcommerce.entitlements

import java.time.Duration
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.stuvvion.stuvcommerce.entitlements.adapter.output.management.ManagementEntitlementSource
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.entitlements.application.port.output.EntitlementSource
import org.stuvvion.stuvcommerce.entitlements.application.service.CachedEntitlementsGate
import org.stuvvion.stuvcommerce.support.MutableClock

class EntitlementsTest {
    private val clock = MutableClock()
    private val org = UUID.randomUUID()

    private class Source(var result: OrgEntitlements? = OrgEntitlements(true, 5, 100), var fail: Boolean = false) : EntitlementSource {
        var calls = 0
        override suspend fun fetch(organizationId: UUID): OrgEntitlements? { calls++; if (fail) error("down"); return result }
    }

    @Test fun `values are cached within the ttl`() = runTest {
        val src = Source(); val gate = CachedEntitlementsGate(src, clock, Duration.ofMinutes(2), Duration.ofMinutes(15))
        gate.forOrganization(org); gate.forOrganization(org)
        assertEquals(1, src.calls)
    }

    @Test fun `when Management is down a recent value is used, an old one is denied (fail-closed)`() = runTest {
        val src = Source(); val gate = CachedEntitlementsGate(src, clock, Duration.ofMinutes(2), Duration.ofMinutes(15))
        assertTrue(gate.forOrganization(org).active)
        src.fail = true
        clock.advance(Duration.ofMinutes(5))
        assertTrue(gate.forOrganization(org).active)
        clock.advance(Duration.ofMinutes(20))
        assertFalse(gate.forOrganization(org).active)
    }

    @Test fun `an organization without subscription is denied and an unknown one never had a value`() = runTest {
        val gate = CachedEntitlementsGate(Source(result = null), clock, Duration.ofMinutes(2), Duration.ofMinutes(15))
        assertFalse(gate.forOrganization(org).active)
        val down = CachedEntitlementsGate(Source(fail = true), clock, Duration.ofMinutes(2), Duration.ofMinutes(15))
        assertFalse(down.forOrganization(UUID.randomUUID()).active)
    }

    @Test fun `grants are mapped to limits and status decides activity`() {
        val payload = mapOf(
            "status" to "ACTIVE",
            "grants" to listOf(mapOf("key" to "ecommerce.products.max", "intValue" to 50), mapOf("key" to "ecommerce.orders.monthly", "intValue" to 1000), mapOf("key" to "cms.entries.max", "intValue" to 7)),
        )
        val e = ManagementEntitlementSource.map(payload)
        assertEquals(OrgEntitlements(true, 50, 1000, storeLimit = 1), e)   // sin `ecommerce.stores.max`: una sola tienda
        val multi = ManagementEntitlementSource.map(payload + ("grants" to listOf(mapOf("key" to "ecommerce.stores.max", "intValue" to 5))))
        assertEquals(5, multi.storeLimit)
        assertFalse(ManagementEntitlementSource.map(mapOf("status" to "SUSPENDED", "grants" to emptyList<Any>())).active)
    }
}
