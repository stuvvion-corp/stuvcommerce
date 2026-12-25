package org.stuvvion.stuvcommerce.orders.application.service

import org.stuvvion.stuvcommerce.invoicing.api.InvoiceItem
import org.stuvvion.stuvcommerce.invoicing.api.PaidOrder
import org.stuvvion.stuvcommerce.notifications.api.NoticeLine
import org.stuvvion.stuvcommerce.notifications.api.OrderNotice
import org.stuvvion.stuvcommerce.orders.domain.model.Order
import org.stuvvion.stuvcommerce.shipping.api.ShipmentView

internal fun Order.toNotice(shipment: ShipmentView? = null) = OrderNotice(
    id, customerEmail, currency, lines.map { NoticeLine(it.name, it.quantity, it.unitCents * it.quantity) },
    subtotalCents, charges.discountCents, charges.discountCode, charges.shippingCents, charges.shippingMethod, totalCents,
    shipment?.carrier, shipment?.tracking, shipment?.trackingUrl,
).copy(giftCardCents = charges.giftCardCents)

internal fun Order.toInvoice() = PaidOrder(
    id, ref, customerEmail, currency, lines.map { InvoiceItem(it.sku, it.name, it.quantity, it.unitCents, it.vatPercent) }, charges.discountCents, charges.shippingCents, totalCents, tender,
)
