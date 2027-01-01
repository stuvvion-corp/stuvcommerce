package org.stuvvion.stuvcommerce.saga.application.service.handler

import org.stuvvion.stuvcommerce.customers.api.TradeApi
import org.stuvvion.stuvcommerce.carts.api.CartsApi
import org.stuvvion.stuvcommerce.customers.api.CustomersApi
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardsApi
import org.stuvvion.stuvcommerce.inventory.api.InventoryApi
import org.stuvvion.stuvcommerce.inventory.api.ReserveResult
import org.stuvvion.stuvcommerce.inventory.api.StockLine
import org.stuvvion.stuvcommerce.orders.api.OrderCharges
import org.stuvvion.stuvcommerce.orders.api.OrdersApi
import org.stuvvion.stuvcommerce.orders.api.PricedLine
import org.stuvvion.stuvcommerce.payments.api.ChargeResult
import org.stuvvion.stuvcommerce.payments.api.PaymentsApi
import org.stuvvion.stuvcommerce.promotions.api.PromotionsApi
import org.stuvvion.stuvcommerce.saga.application.port.output.SagaStepHandler
import org.stuvvion.stuvcommerce.saga.domain.model.SagaState
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStep
import org.stuvvion.stuvcommerce.saga.domain.model.StepResult
import org.stuvvion.stuvcommerce.shipping.api.ShippingAddress
import org.stuvvion.stuvcommerce.shipping.api.ShippingApi

// Cada handler habla SOLO con la `api` de otro contexto. Ejecutar y compensar son idempotentes: la saga puede repetirlos tras un fallo.

class ReserveStockHandler(private val inventory: InventoryApi, private val carts: CartsApi, private val promotions: PromotionsApi, private val giftCards: GiftCardsApi, private val trade: TradeApi) : SagaStepHandler {
    override val step = SagaStep.RESERVE_STOCK
    override suspend fun execute(saga: SagaState): StepResult =
        when (val r = inventory.reserve(saga.organizationId, saga.id, saga.lines.map { StockLine(it.sku, it.quantity) })) {
            is ReserveResult.Reserved -> StepResult.Done
            is ReserveResult.Insufficient -> StepResult.Fail("out_of_stock:${r.sku}")
        }
    /** Última compensación en ejecutarse: aquí ya no hay cobro ni pedido vivos, así que el carrito puede volver a usarse. */
    override suspend fun compensate(saga: SagaState): StepResult {
        inventory.release(saga.organizationId, saga.id)
        promotions.release(saga.organizationId, saga.id)
        giftCards.release(saga.organizationId, saga.id)
        trade.release(saga.organizationId, saga.id)
        carts.reopen(saga.organizationId, saga.id)
        return StepResult.Done
    }
}

class CreateOrderHandler(private val orders: OrdersApi) : SagaStepHandler {
    override val step = SagaStep.CREATE_ORDER
    override suspend fun execute(saga: SagaState): StepResult {
        val t = saga.totals
        orders.createPending(
            saga.organizationId, saga.id, saga.customerEmail, saga.currency, saga.lines.map { PricedLine(it.sku, it.name, it.quantity, it.unitCents, it.vatPercent) }, saga.customerId,
            OrderCharges(t.discountCents, t.discountCode, t.shippingCents, t.shippingMethod, t.giftCardCents), saga.tender,
        )
        return StepResult.Done
    }
    override suspend fun compensate(saga: SagaState): StepResult { orders.cancel(saga.organizationId, saga.id, saga.failureReason ?: "checkout_failed"); return StepResult.Done }
}

class ChargePaymentHandler(private val orders: OrdersApi, private val payments: PaymentsApi) : SagaStepHandler {
    override val step = SagaStep.CHARGE_PAYMENT
    override suspend fun execute(saga: SagaState): StepResult {
        val order = orders.summary(saga.organizationId, saga.id) ?: return StepResult.Retry("order_missing")
        saga.tender?.let { method ->
            val paid = payments.recordOffline(saga.organizationId, saga.id, order.id, order.totalCents - saga.totals.giftCardCents, order.currency, method)
            return if (paid is ChargeResult.Captured) StepResult.Done else StepResult.Fail("payment_not_recorded")
        }
        val token = saga.paymentToken.orEmpty()
        val due = order.totalCents - saga.totals.giftCardCents
        if (token.isEmpty() && due > 0) return StepResult.Fail("missing_payment_token")
        return when (val r = payments.charge(saga.organizationId, saga.id, order.id, due, order.currency, token, saga.customerEmail, saga.totals.taxedDue(saga.lines))) {
            is ChargeResult.Captured -> StepResult.Done
            is ChargeResult.Declined -> StepResult.Fail("payment_declined")
            is ChargeResult.Unavailable -> StepResult.Retry("payment_gateway_unavailable")
            is ChargeResult.Unconfirmed -> StepResult.Retry("payment_unconfirmed")
            is ChargeResult.AwaitingBuyer -> StepResult.Wait("awaiting_payment")
        }
    }
    override suspend fun compensate(saga: SagaState): StepResult =
        if (payments.refund(saga.organizationId, saga.id)) StepResult.Done else StepResult.Retry("refund_pending")
}

class CreateShipmentHandler(private val orders: OrdersApi, private val shipping: ShippingApi) : SagaStepHandler {
    override val step = SagaStep.CREATE_SHIPMENT
    override suspend fun execute(saga: SagaState): StepResult {
        if (saga.tender?.atCounter == true) return StepResult.Done   // en el mostrador el comprador se lleva la compra
        val order = orders.summary(saga.organizationId, saga.id) ?: return StepResult.Retry("order_missing")
        val a = saga.address
        shipping.create(saga.organizationId, saga.id, order.id, ShippingAddress(a.recipient, a.line1, a.city, a.postalCode, a.country))
        return StepResult.Done
    }
    override suspend fun compensate(saga: SagaState): StepResult { shipping.cancel(saga.organizationId, saga.id); return StepResult.Done }
}

/** Último paso: confirma. No puede fallar por negocio (solo reintentarse); por eso va al final. */
class FinalizeHandler(
    private val inventory: InventoryApi, private val orders: OrdersApi, private val carts: CartsApi, private val customers: CustomersApi,
) : SagaStepHandler {
    override val step = SagaStep.FINALIZE
    override suspend fun execute(saga: SagaState): StepResult {
        inventory.commit(saga.organizationId, saga.id)
        orders.confirm(saga.organizationId, saga.id)
        carts.convert(saga.organizationId, saga.id)
        if (saga.customerId == null && saga.customerEmail.isNotEmpty()) customers.recordGuest(saga.organizationId, saga.customerEmail, saga.address.recipient)
        return StepResult.Done
    }
    override suspend fun compensate(saga: SagaState): StepResult = StepResult.Done
}
