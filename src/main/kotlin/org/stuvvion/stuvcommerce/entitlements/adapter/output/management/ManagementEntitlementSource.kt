package org.stuvvion.stuvcommerce.entitlements.adapter.output.management

import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import org.springframework.web.reactive.function.client.awaitBody
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.entitlements.application.port.output.EntitlementSource

/** GET /api/v1/organizations/{id}/entitlements?appKey=… (mismo contrato que usa StuvGraph). */
class ManagementEntitlementSource(
    private val web: WebClient,
    private val tokens: ServiceTokenProvider,
    private val appKey: String,
) : EntitlementSource {

    override suspend fun fetch(organizationId: UUID): OrgEntitlements? {
        val token = tokens.token()
        val body = try {
            web.get().uri { it.path("/api/v1/organizations/{id}/entitlements").queryParam("appKey", appKey).build(organizationId) }
                .headers { it.setBearerAuth(token) }.retrieve().awaitBody<Map<String, Any?>>()
        } catch (e: WebClientResponseException) {
            when (e.statusCode) {
                HttpStatus.NOT_FOUND -> return null
                HttpStatus.UNAUTHORIZED -> { tokens.token(forceRefresh = true); throw e } // el siguiente intento usa un token nuevo
                else -> throw e
            }
        }
        return map(body)
    }

    internal companion object {
        private val ACTIVE = setOf("TRIAL", "ACTIVE")

        /** Si el plan aún no publica `ecommerce.stores.max`, se asume una sola tienda (plan Starter del Documento Maestro §16): nunca más de lo pagado. */
        const val DEFAULT_STORE_LIMIT = 1L

        @Suppress("UNCHECKED_CAST")
        fun map(payload: Map<String, Any?>): OrgEntitlements {
            val grants = (payload["grants"] as? List<Map<String, Any?>>).orEmpty()
            fun int(key: String): Long? = grants.firstOrNull { it["key"] == key }?.get("intValue")?.let { (it as? Number)?.toLong() }
            return OrgEntitlements(
                active = (payload["status"] as? String) in ACTIVE,
                productLimit = int("ecommerce.products.max"),
                monthlyOrderLimit = int("ecommerce.orders.monthly"),
                storeLimit = int("ecommerce.stores.max") ?: DEFAULT_STORE_LIMIT,
            )
        }
    }
}
