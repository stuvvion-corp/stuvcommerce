package org.stuvvion.stuvcommerce.entitlements.application.port.output

import java.util.UUID
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements

interface EntitlementSource {
    /** null = la organización no tiene suscripción a esta app. Lanza si Management no está disponible. */
    suspend fun fetch(organizationId: UUID): OrgEntitlements?
}
