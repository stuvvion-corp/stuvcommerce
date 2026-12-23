package org.stuvvion.stuvcommerce.promotions.application.port.input

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.promotions.domain.model.Discount
import org.stuvvion.stuvcommerce.promotions.domain.model.DiscountKind

data class DiscountInput(
    val code: String, val kind: DiscountKind, val percent: Int?, val amountCents: Long?, val currency: String?, val minSubtotalCents: Long, val usageLimit: Int?,
    val oncePerCustomer: Boolean, val startsAt: Instant?, val endsAt: Instant?, val active: Boolean,
)

interface ManageDiscounts {
    suspend fun list(organizationId: UUID): List<Discount>
    suspend fun create(organizationId: UUID, input: DiscountInput): Discount
    suspend fun update(organizationId: UUID, id: UUID, input: DiscountInput): Discount
}
