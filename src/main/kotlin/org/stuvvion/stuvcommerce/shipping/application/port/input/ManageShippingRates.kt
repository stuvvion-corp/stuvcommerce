package org.stuvvion.stuvcommerce.shipping.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.shipping.domain.model.ShippingRate

data class ShippingRateInput(
    val name: String, val currency: String, val priceCents: Long, val freeFromCents: Long?, val countries: List<String>, val cities: List<String>,
    val minDays: Int?, val maxDays: Int?, val active: Boolean, val position: Int,
)

interface ManageShippingRates {
    suspend fun list(organizationId: UUID): List<ShippingRate>
    suspend fun create(organizationId: UUID, input: ShippingRateInput): ShippingRate
    suspend fun update(organizationId: UUID, id: UUID, input: ShippingRateInput): ShippingRate
}
