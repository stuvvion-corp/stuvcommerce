package org.stuvvion.stuvcommerce.shipping.api

import java.util.UUID

data class ShippingAddress(val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String)

/** Idempotente por (organización, ref). */
interface ShippingApi {
    /** Devuelve el tracking. */
    suspend fun create(organizationId: UUID, ref: UUID, orderId: UUID, address: ShippingAddress): String
    suspend fun cancel(organizationId: UUID, ref: UUID)
}
