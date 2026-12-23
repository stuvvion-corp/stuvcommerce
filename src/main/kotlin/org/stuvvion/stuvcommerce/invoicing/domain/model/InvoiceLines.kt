package org.stuvvion.stuvcommerce.invoicing.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import org.stuvvion.stuvcommerce.invoicing.api.PaidOrder

/**
 * Facturación calcula el IVA por línea sobre la base (redondeo HALF_UP) y exige que los pagos sumen el total.
 * Los precios de la tienda incluyen IVA, así que aquí se buscan bases cuyo total sea exactamente lo cobrado.
 * No todo importe es «base + IVA» de una línea: el céntimo que falte se pasa a otra línea o, si no se puede, va en una línea de ajuste.
 * PENDIENTE de validar con el contador.
 */
object InvoiceLines {
    private const val SHIPPING = "ENVIO"
    private const val ROUNDING = "AJUSTE"

    fun tax(netCents: Long, vat: Int): Long = (netCents * vat + 50) / 100
    private fun gross(netCents: Long, vat: Int) = netCents + tax(netCents, vat)

    /** La mayor base cuyo total no pasa de [grossCents]. */
    private fun netBelow(grossCents: Long, vat: Int): Long {
        var n = grossCents * 100 / (100 + vat)
        while (gross(n, vat) > grossCents) n--
        while (gross(n + 1, vat) <= grossCents) n++
        return n
    }

    private class Line(val code: String, val description: String, val quantity: Int, val listCents: Long, val chargedCents: Long, var net: Long)

    fun of(order: PaidOrder, vat: Int): List<InvoiceLine> {
        val amounts = order.items.map { Math.multiplyExact(it.unitCents, it.quantity.toLong()) }
        val discounts = spread(order.discountCents, amounts)
        val lines = order.items.mapIndexed { i, it ->
            val charged = amounts[i] - discounts[i]
            Line(it.code.take(25), it.description.take(300), it.quantity, amounts[i], charged, netBelow(charged, vat))
        }.toMutableList()
        if (order.shippingCents > 0) lines += Line(SHIPPING, "Envío", 1, order.shippingCents, order.shippingCents, netBelow(order.shippingCents, vat))

        var missing = order.totalCents - lines.sumOf { gross(it.net, vat) }
        for (l in lines) {
            if (missing > 0 && gross(l.net + 1, vat) - gross(l.net, vat) == 1L) { l.net += 1; missing -= 1 }
        }
        // Una base de 1 céntimo no lleva IVA: cada línea de ajuste suma exactamente 1.
        repeat(missing.toInt()) { lines += Line(ROUNDING, "Ajuste de redondeo", 1, 1, 1, 1) }
        check(lines.sumOf { gross(it.net, vat) } == order.totalCents) { "invoice total does not match the charge" }

        return lines.map { l ->
            val listNet = if (l.chargedCents == l.listCents) l.net else maxOf(l.net, netBelow(l.listCents, vat))
            val unit = BigDecimal.valueOf(listNet, 2).divide(BigDecimal(l.quantity), 6, RoundingMode.HALF_UP)
            InvoiceLine(l.code, l.description, l.quantity, unit, BigDecimal.valueOf(listNet - l.net, 2))
        }
    }

    /** Reparte [discount] en proporción a [amounts], al céntimo. */
    private fun spread(discount: Long, amounts: List<Long>): List<Long> {
        val total = amounts.sum()
        if (discount <= 0 || total <= 0) return amounts.map { 0 }
        val shares = amounts.map { discount * it / total }.toMutableList()
        var rest = discount - shares.sum()
        for (i in amounts.indices) {
            if (rest > 0 && shares[i] < amounts[i]) { shares[i] = shares[i] + 1; rest-- }
        }
        return shares
    }
}
