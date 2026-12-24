package org.stuvvion.stuvcommerce.shared.domain

/** Parte de un cobro (IVA incluido) con su tarifa; null = la de la tienda. */
data class TaxedAmount(val vatPercent: Int?, val grossCents: Long)

/** Reparte [discount] en proporción a [amounts], al céntimo. Cobro y factura usan el mismo reparto. */
fun spreadDiscount(discount: Long, amounts: List<Long>): List<Long> {
    val total = amounts.sum()
    if (discount <= 0 || total <= 0) return amounts.map { 0 }
    val shares = amounts.map { discount * it / total }.toMutableList()
    var rest = discount - shares.sum()
    for (i in amounts.indices) {
        if (rest > 0 && shares[i] < amounts[i]) { shares[i] = shares[i] + 1; rest-- }
    }
    return shares
}
