package org.stuvvion.stuvcommerce.shipping.adapter.input.web.dto.request

import org.stuvvion.stuvcommerce.shipping.application.port.input.ShippingRateInput

/** Sin `countries`, llega a todos los países. `cities` acota la tarifa dentro de un único país. `freeFromCents`: gratis desde ese importe de compra. */
data class ShippingRateRequest(
    val name: String, val currency: String, val priceCents: Long, val freeFromCents: Long? = null, val countries: List<String> = emptyList(), val cities: List<String> = emptyList(),
    val minDays: Int? = null, val maxDays: Int? = null, val active: Boolean = true, val position: Int = 0,
) {
    fun toInput() = ShippingRateInput(name, currency, priceCents, freeFromCents, countries, cities, minDays, maxDays, active, position)
}
