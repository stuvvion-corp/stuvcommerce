package org.stuvvion.stuvcommerce.shared.domain

/** Importe en la unidad menor de la moneda (centavos). Nunca se usa coma flotante para dinero. */
@JvmInline
value class Cents(val value: Long) {
    init { require(value >= 0) { "amount must not be negative" } }
    operator fun plus(o: Cents) = Cents(Math.addExact(value, o.value))
    fun times(qty: Int) = Cents(Math.multiplyExact(value, qty.toLong()))
}

/** ISO 4217 en mayúsculas (USD, EUR…). */
@JvmInline
value class Currency(val code: String) {
    init { require(code.length == 3 && code.all { it in 'A'..'Z' }) { "currency must be 3 uppercase letters" } }
}
