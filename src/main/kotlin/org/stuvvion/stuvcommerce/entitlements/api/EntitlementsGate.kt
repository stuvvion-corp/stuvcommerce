package org.stuvvion.stuvcommerce.entitlements.api

import java.util.UUID

/**
 * Lo que la suscripción de la organización (decidida por Management) permite hacer en StuvCommerce.
 * Un límite null significa "sin límite".
 */
data class OrgEntitlements(val active: Boolean, val productLimit: Long?, val monthlyOrderLimit: Long?, val storeLimit: Long? = null) {
    companion object { val NONE = OrgEntitlements(false, null, null) }
}

interface EntitlementsGate {
    /** Nunca lanza: si Management no responde y no hay dato fresco, devuelve [OrgEntitlements.NONE] (fail-closed). */
    suspend fun forOrganization(organizationId: UUID): OrgEntitlements
}

/** Informa de consumo a Management (idempotente por `eventId`). */
interface UsageReporter {
    suspend fun report(organizationId: UUID, eventId: UUID, metric: String, quantity: Long, unit: String)
}
