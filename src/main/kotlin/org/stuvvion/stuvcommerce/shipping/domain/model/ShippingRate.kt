package org.stuvvion.stuvcommerce.shipping.domain.model

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.folded

data class ShippingRate(
    val id: UUID, val organizationId: UUID, val name: String, val currency: String, val priceCents: Long,
    /** Gratis desde este importe de compra. */
    val freeFromCents: Long?,
    /** Países ISO; vacío = todos. */
    val countries: List<String>,
    /** Ciudades sin tildes ni mayúsculas; vacío = todas. */
    val cities: List<String>,
    val minDays: Int?, val maxDays: Int?, val active: Boolean, val position: Int, val createdAt: Instant,
) {
    fun reaches(country: String, city: String): Boolean =
        (countries.isEmpty() || country.uppercase() in countries) && (cities.isEmpty() || city.folded() in cities)

    fun priceFor(orderCents: Long): Long = if (freeFromCents != null && orderCents >= freeFromCents) 0 else priceCents
}
