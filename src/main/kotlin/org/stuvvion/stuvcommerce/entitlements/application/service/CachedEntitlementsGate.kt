package org.stuvvion.stuvcommerce.entitlements.application.service

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.entitlements.application.port.output.EntitlementSource

/**
 * Caché con TTL corto. Si Management falla: se usa el último dato conocido solo mientras esté dentro de [staleGrace]; pasado ese tiempo
 * se deniega (fail-closed). Una organización sin suscripción también se deniega.
 */
class CachedEntitlementsGate(
    private val source: EntitlementSource,
    private val clock: Clock,
    private val ttl: Duration,
    private val staleGrace: Duration,
) : EntitlementsGate {

    private data class Entry(val value: OrgEntitlements, val at: Instant)
    private val cache = ConcurrentHashMap<UUID, Entry>()

    override suspend fun forOrganization(organizationId: UUID): OrgEntitlements {
        val now = clock.instant()
        val hit = cache[organizationId]
        if (hit != null && Duration.between(hit.at, now) <= ttl) return hit.value
        return try {
            val fresh = source.fetch(organizationId) ?: OrgEntitlements.NONE
            cache[organizationId] = Entry(fresh, now)
            fresh
        } catch (e: Exception) {
            if (hit != null && Duration.between(hit.at, now) <= staleGrace) hit.value else OrgEntitlements.NONE
        }
    }
}
