package org.stuvvion.stuvcommerce.invoicing

import org.junit.jupiter.api.Test
import org.stuvvion.stuvcommerce.invoicing.domain.model.sriPaymentMethod
import org.stuvvion.stuvcommerce.shared.domain.Tender
import kotlin.test.assertEquals

class PaymentMethodTest {
    @Test
    fun `la factura lleva la forma de pago con la que se cobro`() {
        assertEquals("01", sriPaymentMethod(Tender.CASH))
        assertEquals("20", sriPaymentMethod(Tender.TRANSFER))
        assertEquals("19", sriPaymentMethod(Tender.CARD_TERMINAL))
        assertEquals("19", sriPaymentMethod(null))
    }
}
