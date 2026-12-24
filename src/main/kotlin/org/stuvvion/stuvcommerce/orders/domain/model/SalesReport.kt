package org.stuvvion.stuvcommerce.orders.domain.model

import java.time.LocalDate

/** Ventas = pedidos confirmados. Los reembolsados se cuentan aparte (siempre son reembolsos completos). */
data class DaySales(val date: LocalDate, val orders: Long, val salesCents: Long)
data class ProductSales(val sku: String, val name: String, val quantity: Long, val amountCents: Long)
/** No se suman monedas distintas. [topProducts] va antes de descuentos. */
data class CurrencySales(
    val currency: String, val orders: Long, val salesCents: Long, val refundedOrders: Long, val refundedCents: Long, val byDay: List<DaySales>, val topProducts: List<ProductSales>,
)
data class SalesReport(val from: LocalDate, val to: LocalDate, val zone: String, val currencies: List<CurrencySales>)
