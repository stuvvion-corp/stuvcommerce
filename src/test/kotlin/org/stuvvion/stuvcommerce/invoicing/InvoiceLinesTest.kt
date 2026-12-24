package org.stuvvion.stuvcommerce.invoicing

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.stuvvion.stuvcommerce.invoicing.api.InvoiceItem
import org.stuvvion.stuvcommerce.invoicing.api.PaidOrder
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceLine
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceLines

class InvoiceLinesTest {
    private fun order(items: List<InvoiceItem>, discount: Long = 0, shipping: Long = 0) =
        PaidOrder(UUID.randomUUID(), UUID.randomUUID(), "a@b.ec", "USD", items, discount, shipping, items.sumOf { it.unitCents * it.quantity } - discount + shipping)

    /** Lo mismo que calcula facturación: base por línea a 2 decimales e IVA por línea, HALF_UP. */
    private fun invoiced(lines: List<InvoiceLine>, vat: Int): Long = lines.sumOf { l ->
        val net = BigDecimal(l.quantity).multiply(l.unitPrice).subtract(l.discount).setScale(2, RoundingMode.HALF_UP)
        val tax = net.multiply(BigDecimal(vat)).divide(BigDecimal(100)).setScale(2, RoundingMode.HALF_UP)
        net.add(tax).movePointRight(2).longValueExact()
    }

    @Test fun `every single amount is invoiced to the cent`() {
        for (vat in listOf(0, 5, 15)) for (cents in 1L..5_000L) {
            val o = order(listOf(InvoiceItem("A", "A", 1, cents)))
            assertEquals(cents, invoiced(InvoiceLines.of(o, vat), vat), "vat=$vat cents=$cents")
        }
    }

    @Test fun `carts with quantities, discounts and shipping add up to what was charged`() {
        val random = Random(7)
        repeat(3_000) {
            val items = List(random.nextInt(1, 6)) { i -> InvoiceItem("S$i", "P$i", random.nextInt(1, 1_001), random.nextLong(1, 200_000)) }
            val subtotal = items.sumOf { it.unitCents * it.quantity }
            val o = order(items, discount = random.nextLong(0, subtotal), shipping = random.nextLong(0, 2_000))
            val vat = listOf(0, 5, 15).random(random)
            val lines = InvoiceLines.of(o, vat)
            assertEquals(o.totalCents, invoiced(lines, vat), "$o vat=$vat")
            assertTrue(lines.all { it.discount.signum() >= 0 && it.unitPrice.signum() >= 0 && it.unitPrice.scale() <= 6 })
        }
    }

    @Test fun `products with their own rate are invoiced at it and still add up`() {
        val random = Random(11)
        repeat(3_000) {
            val items = List(random.nextInt(1, 6)) { i -> InvoiceItem("S$i", "P$i", random.nextInt(1, 20), random.nextLong(1, 200_000), listOf(null, 0, 5, 15).random(random)) }
            val subtotal = items.sumOf { it.unitCents * it.quantity }
            val o = order(items, discount = random.nextLong(0, subtotal), shipping = random.nextLong(0, 2_000))
            val lines = InvoiceLines.of(o, 15)
            assertEquals(o.totalCents, lines.sumOf { invoiced(listOf(it), it.vatPercent ?: 15) }, "$o")
            items.forEach { item -> assertEquals(item.vatPercent ?: 15, lines.first { it.code == item.code }.vatPercent ?: 15) }
        }
    }
}
