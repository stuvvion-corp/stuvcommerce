package org.stuvvion.stuvcommerce.orders.application.service

import org.stuvvion.stuvcommerce.customers.api.TradeApi
import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardsApi
import org.stuvvion.stuvcommerce.inventory.api.InventoryApi
import org.stuvvion.stuvcommerce.inventory.api.StockLine
import org.stuvvion.stuvcommerce.invoicing.api.InvoicingApi
import org.stuvvion.stuvcommerce.notifications.api.NotificationsApi
import org.stuvvion.stuvcommerce.notifications.api.OrderEvent
import org.stuvvion.stuvcommerce.orders.application.port.input.ManageOrders
import org.stuvvion.stuvcommerce.orders.application.port.output.OrderRepository
import org.stuvvion.stuvcommerce.orders.domain.model.Order
import org.stuvvion.stuvcommerce.orders.domain.model.OrderStatus
import org.stuvvion.stuvcommerce.payments.api.PaymentsApi
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shipping.api.ShipmentUpdate
import org.stuvvion.stuvcommerce.shipping.api.ShippingApi

/** Lo que hace el comercio con un pedido ya pagado. */
class FulfillmentService(
    private val repo: OrderRepository, private val shipping: ShippingApi, private val payments: PaymentsApi, private val inventory: InventoryApi,
    private val notifications: NotificationsApi, private val invoicing: InvoicingApi, private val tx: TransactionRunner, private val clock: Clock, private val giftCards: GiftCardsApi,
    private val trade: TradeApi,
) : ManageOrders {

    override suspend fun updateShipment(organizationId: UUID, orderId: UUID, update: ShipmentUpdate): Order {
        val order = confirmed(organizationId, orderId)
        if (order.tender?.atCounter == true) throw ConflictException("a counter sale has no shipment")
        tx.inTransaction {
            shipping.update(organizationId, order.ref, update)
            val shipment = shipping.forOrders(organizationId, listOf(orderId))[orderId]
            notifications.order(organizationId, if (update.delivered) OrderEvent.DELIVERED else OrderEvent.SHIPPED, order.toNotice(shipment))
        }
        return order
    }

    /**
     * Devuelve el importe completo. El dinero va primero: si la pasarela no lo confirma, el pedido no cambia y se puede repetir sin devolver dos veces.
     * El cambio de estado decide quién repone las existencias, así que dos peticiones a la vez las reponen una sola vez.
     */
    override suspend fun refund(organizationId: UUID, orderId: UUID, restock: Boolean): Order {
        val order = confirmed(organizationId, orderId)
        if (!payments.refund(organizationId, order.ref)) throw ConflictException("refund_not_confirmed: the gateway did not confirm the refund; try again later")
        tx.inTransaction {
            if (repo.transition(organizationId, order.ref, OrderStatus.CONFIRMED.name, OrderStatus.REFUNDED.name, null, clock.instant())) {
                shipping.cancel(organizationId, order.ref)
                if (order.tender?.atCounter != true) notifications.order(organizationId, OrderEvent.REFUNDED, order.toNotice())
                invoicing.orderRefunded(organizationId, orderId)
                giftCards.release(organizationId, order.ref)
                trade.release(organizationId, order.ref)
                if (restock) inventory.restock(organizationId, order.lines.map { StockLine(it.sku, it.quantity) })
            }
        }
        return repo.find(organizationId, orderId)!!
    }

    private suspend fun confirmed(org: UUID, id: UUID): Order {
        val order = repo.find(org, id) ?: throw NotFoundException("order not found")
        if (order.status != OrderStatus.CONFIRMED) throw ConflictException("the order is ${order.status.name.lowercase()}")
        return order
    }
}
