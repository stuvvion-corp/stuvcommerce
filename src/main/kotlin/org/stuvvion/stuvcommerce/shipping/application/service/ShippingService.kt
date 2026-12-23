package org.stuvvion.stuvcommerce.shipping.application.service

import java.net.URI
import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shared.domain.folded
import org.stuvvion.stuvcommerce.shipping.api.ShipmentUpdate
import org.stuvvion.stuvcommerce.shipping.api.ShippingAddress
import org.stuvvion.stuvcommerce.shipping.api.ShippingApi
import org.stuvvion.stuvcommerce.shipping.api.ShippingOption
import org.stuvvion.stuvcommerce.shipping.api.ShippingQuote
import org.stuvvion.stuvcommerce.shipping.application.port.input.ManageShippingRates
import org.stuvvion.stuvcommerce.shipping.application.port.input.ShippingRateInput
import org.stuvvion.stuvcommerce.shipping.application.port.output.ShipmentRepository
import org.stuvvion.stuvcommerce.shipping.application.port.output.ShippingRateRepository
import org.stuvvion.stuvcommerce.shipping.domain.model.ShippingRate

/** Tarifas del comercio y registro de sus envíos. La guía la escribe el comercio; un transportista conectado sería otro puerto de salida. */
class ShippingService(private val shipments: ShipmentRepository, private val rates: ShippingRateRepository, private val clock: Clock) : ShippingApi, ManageShippingRates {

    override suspend fun quote(organizationId: UUID, currency: String, country: String, city: String, orderCents: Long): ShippingQuote {
        val active = rates.list(organizationId).filter { it.active }
        val options = active.filter { it.currency == currency && it.reaches(country, city) }.map { ShippingOption(it.id, it.name, it.priceFor(orderCents), it.minDays, it.maxDays) }
        return ShippingQuote(active.isNotEmpty(), options)
    }

    override suspend fun create(organizationId: UUID, ref: UUID, orderId: UUID, address: ShippingAddress) = shipments.createIfAbsent(organizationId, ref, orderId, address, clock.instant())
    override suspend fun cancel(organizationId: UUID, ref: UUID) = shipments.cancel(organizationId, ref)
    override suspend fun forOrders(organizationId: UUID, orderIds: Collection<UUID>) = shipments.forOrders(organizationId, orderIds)

    override suspend fun update(organizationId: UUID, ref: UUID, update: ShipmentUpdate) {
        val clean = ShipmentUpdate(update.delivered, text("carrier", update.carrier, 80), text("tracking", update.tracking, 120), text("trackingUrl", update.trackingUrl, 500)?.also(::requireWebUrl))
        if (!shipments.update(organizationId, ref, clean, clock.instant())) throw ConflictException("the order has no shipment to update")
    }

    override suspend fun list(organizationId: UUID): List<ShippingRate> = rates.list(organizationId)

    override suspend fun create(organizationId: UUID, input: ShippingRateInput): ShippingRate {
        if (rates.list(organizationId).size >= MAX_RATES) throw ConflictException("at most $MAX_RATES shipping rates")
        return build(organizationId, UUID.randomUUID(), input).also { rates.insert(it) }
    }

    override suspend fun update(organizationId: UUID, id: UUID, input: ShippingRateInput): ShippingRate {
        val current = rates.list(organizationId).firstOrNull { it.id == id } ?: throw NotFoundException("shipping rate not found")
        return build(organizationId, id, input).copy(createdAt = current.createdAt).also { rates.update(it) }
    }

    private fun build(org: UUID, id: UUID, i: ShippingRateInput): ShippingRate {
        val currency = i.currency.trim().uppercase()
        val countries = i.countries.map { it.trim().uppercase() }.distinct()
        val cities = i.cities.map { it.folded() }.filter { it.isNotEmpty() }.distinct()
        if (currency.length != 3 || !currency.all { it in 'A'..'Z' }) throw InvalidInputException("invalid currency")
        if (i.priceCents !in 0..MAX_CENTS || (i.freeFromCents != null && i.freeFromCents !in 1..MAX_CENTS)) throw InvalidInputException("invalid price")
        if (countries.any { c -> c.length != 2 || !c.all { it in 'A'..'Z' } }) throw InvalidInputException("countries must be ISO codes such as EC")
        if (cities.size > 300 || cities.any { it.length > 100 }) throw InvalidInputException("too many cities")
        if (cities.isNotEmpty() && countries.size != 1) throw InvalidInputException("cities need exactly one country")
        if (listOfNotNull(i.minDays, i.maxDays).any { it !in 0..365 } || (i.maxDays != null && i.minDays == null) || (i.minDays != null && i.maxDays != null && i.maxDays < i.minDays)) throw InvalidInputException("invalid delivery days")
        return ShippingRate(id, org, text("name", i.name, 80) ?: throw InvalidInputException("name is required"), currency, i.priceCents, i.freeFromCents, countries, cities, i.minDays, i.maxDays, i.active, i.position, clock.instant())
    }

    private fun text(field: String, v: String?, max: Int): String? = v?.trim()?.ifEmpty { null }?.also { if (it.length > max) throw InvalidInputException("$field must have at most $max characters") }
    private fun requireWebUrl(v: String) {
        val uri = runCatching { URI(v) }.getOrNull()
        if (uri?.scheme?.lowercase() !in setOf("https", "http") || uri?.host.isNullOrEmpty()) throw InvalidInputException("trackingUrl must be a web address")
    }

    private companion object { const val MAX_RATES = 100; const val MAX_CENTS = 100_000_000_00L }
}
