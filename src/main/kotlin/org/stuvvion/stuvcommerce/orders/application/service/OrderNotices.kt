package org.stuvvion.stuvcommerce.orders.application.service

import org.stuvvion.stuvcommerce.notifications.api.NoticeLine
import org.stuvvion.stuvcommerce.notifications.api.OrderNotice
import org.stuvvion.stuvcommerce.orders.domain.model.Order
import org.stuvvion.stuvcommerce.shipping.api.ShipmentView

internal fun Order.toNotice(shipment: ShipmentView? = null) = OrderNotice(
    id, customerEmail, currency, lines.map { NoticeLine(it.name, it.quantity, it.unitCents * it.quantity) },
    subtotalCents, charges.discountCents, charges.discountCode, charges.shippingCents, charges.shippingMethod, totalCents,
    shipment?.carrier, shipment?.tracking, shipment?.trackingUrl,
)
