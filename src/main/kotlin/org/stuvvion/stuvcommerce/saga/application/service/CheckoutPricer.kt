package org.stuvvion.stuvcommerce.saga.application.service

import java.util.UUID
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardBalance
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardsApi
import org.stuvvion.stuvcommerce.promotions.api.DiscountIssue
import org.stuvvion.stuvcommerce.promotions.api.DiscountResult
import org.stuvvion.stuvcommerce.promotions.api.PromotionsApi
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutQuote
import org.stuvvion.stuvcommerce.saga.domain.model.SagaLine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaTotals
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shipping.api.ShippingApi
import org.stuvvion.stuvcommerce.shipping.api.ShippingQuote

data class PricingRequest(
    val organizationId: UUID, val currency: String, val lines: List<SagaLine>, val country: String?, val city: String?,
    val shippingRateId: UUID?, val discountCode: String?, val customerEmail: String?, val giftCardCode: String? = null,
    /** false en el mostrador: no hay envío. */
    val ships: Boolean = true,
    /** Descuento de cliente de empresa. No se suma al de un código: vale el mayor. */
    val tradePercent: Int = 0,
)

/** Única forma de calcular el total de una compra: la usan la cotización que ve el comprador y el cobro. */
class CheckoutPricer(private val shipping: ShippingApi, private val promotions: PromotionsApi, private val giftCards: GiftCardsApi) {

    suspend fun quote(r: PricingRequest): CheckoutQuote {
        val subtotal = r.lines.fold(0L) { acc, l -> Math.addExact(acc, Math.multiplyExact(l.unitCents, l.quantity.toLong())) }
        val discount = r.discountCode?.trim()?.ifEmpty { null }?.let { promotions.evaluate(r.organizationId, it, r.currency, subtotal, r.customerEmail) }
        val applied = discount as? DiscountResult.Applied
        val trade = subtotal * r.tradePercent / 100
        val byTrade = trade > (applied?.discountCents ?: 0)
        val discountCents = if (byTrade) trade else applied?.discountCents ?: 0
        // Si gana el de empresa, el código no se gasta (salvo que dé envío gratis).
        val code = applied?.takeIf { !byTrade || it.freeShipping }?.code
        val afterDiscount = subtotal - discountCents
        val available = if (!r.ships) ShippingQuote(false, emptyList())
        else if (r.country == null) ShippingQuote(shipping.quote(r.organizationId, r.currency, "", "", afterDiscount).required, emptyList())
        else shipping.quote(r.organizationId, r.currency, r.country, r.city.orEmpty(), afterDiscount)
        val options = if (applied?.freeShipping == true) available.options.map { it.copy(priceCents = 0) } else available.options
        val chosen = options.firstOrNull { it.id == r.shippingRateId }
        val total = Math.addExact(afterDiscount, chosen?.priceCents ?: 0)
        val card = r.giftCardCode?.trim()?.ifEmpty { null }?.let { giftCards.balance(r.organizationId, it, r.currency) }
        val gift = (card as? GiftCardBalance.Usable)?.let { minOf(it.balanceCents, total) } ?: 0
        return CheckoutQuote(
            r.currency, subtotal, discountCents, code, (discount as? DiscountResult.Rejected)?.issue, available.required, options, chosen, total,
            giftCardCents = gift, giftCardIssue = (card as? GiftCardBalance.Rejected)?.issue, amountDueCents = total - gift, tradeDiscountPercent = if (byTrade) r.tradePercent else 0,
        )
    }

    /** Totales con los que se cobra: aquí un código que no vale o un envío sin elegir detienen la compra. */
    suspend fun charge(r: PricingRequest): SagaTotals {
        val q = quote(r)
        q.discountIssue?.let { issue: DiscountIssue -> throw ConflictException("discount_${issue.name.lowercase()}") }
        q.giftCardIssue?.let { throw ConflictException("gift_card_${it.name.lowercase()}") }
        if (q.shippingRequired && q.shipping == null) throw when {
            q.shippingOptions.isEmpty() -> ConflictException("shipping_unavailable: the store does not ship to this address")
            r.shippingRateId == null -> InvalidInputException("shippingRateId is required")
            else -> ConflictException("shipping_option_unavailable")
        }
        return SagaTotals(q.discountCents, q.discountCode, q.shipping?.priceCents ?: 0, q.shipping?.name, q.giftCardCents).also { check(it.totalOf(r.lines) == q.totalCents) }
    }
}
