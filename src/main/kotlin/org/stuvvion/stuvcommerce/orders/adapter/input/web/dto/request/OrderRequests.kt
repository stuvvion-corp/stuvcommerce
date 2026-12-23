package org.stuvvion.stuvcommerce.orders.adapter.input.web.dto.request

import org.stuvvion.stuvcommerce.shipping.api.ShipmentUpdate

/** Sin `delivered` el envío queda como enviado. Se puede repetir para corregir la guía. */
data class ShipmentRequest(val delivered: Boolean = false, val carrier: String? = null, val tracking: String? = null, val trackingUrl: String? = null) {
    fun toUpdate() = ShipmentUpdate(delivered, carrier, tracking, trackingUrl)
}
/** `restock`: los productos vuelven a las existencias. */
data class RefundRequest(val restock: Boolean = false)
