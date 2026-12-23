package org.stuvvion.stuvcommerce.shipping.adapter.input.web.dto.response

import java.util.UUID
import org.stuvvion.stuvcommerce.shipping.domain.model.ShippingRate

data class ShippingRateResponse(
    val id: UUID, val name: String, val currency: String, val priceCents: Long, val freeFromCents: Long?, val countries: List<String>, val cities: List<String>,
    val minDays: Int?, val maxDays: Int?, val active: Boolean, val position: Int,
)
fun ShippingRate.toResponse() = ShippingRateResponse(id, name, currency, priceCents, freeFromCents, countries, cities, minDays, maxDays, active, position)
