package org.stuvvion.stuvcommerce.orders.api

import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.Tender

data class PricedLine(val sku: String, val name: String, val quantity: Int, val unitCents: Long, val vatPercent: Int? = null)
/** Lo que se suma o resta al valor de los productos. */
data class OrderCharges(val discountCents: Long = 0, val discountCode: String? = null, val shippingCents: Long = 0, val shippingMethod: String? = null, val giftCardCents: Long = 0)
data class OrderSummary(val id: UUID, val totalCents: Long, val currency: String, val status: String)

/** Idempotente por (organización, ref). `ref` es el id de la saga. */
interface OrdersApi {
    suspend fun createPending(organizationId: UUID, ref: UUID, customerEmail: String, currency: String, lines: List<PricedLine>, customerId: UUID? = null, charges: OrderCharges = OrderCharges(), tender: Tender? = null): OrderSummary
    suspend fun summary(organizationId: UUID, ref: UUID): OrderSummary?
    suspend fun confirm(organizationId: UUID, ref: UUID)
    suspend fun cancel(organizationId: UUID, ref: UUID, reason: String)
    suspend fun countSince(organizationId: UUID, since: java.time.Instant): Long
}
