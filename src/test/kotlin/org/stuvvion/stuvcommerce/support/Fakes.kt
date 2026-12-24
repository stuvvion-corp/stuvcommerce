package org.stuvvion.stuvcommerce.support

import org.stuvvion.stuvcommerce.giftcards.api.GiftCardBalance
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardIssue
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardsApi
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.api.CatalogApi
import org.stuvvion.stuvcommerce.catalog.api.SellableProduct
import org.stuvvion.stuvcommerce.orders.api.OrderCharges
import org.stuvvion.stuvcommerce.promotions.api.DiscountIssue
import org.stuvvion.stuvcommerce.promotions.api.DiscountResult
import org.stuvvion.stuvcommerce.promotions.api.PromotionsApi
import org.stuvvion.stuvcommerce.shipping.api.ShipmentUpdate
import org.stuvvion.stuvcommerce.shipping.api.ShipmentView
import org.stuvvion.stuvcommerce.shipping.api.ShippingAddress
import org.stuvvion.stuvcommerce.shipping.api.ShippingApi
import org.stuvvion.stuvcommerce.shipping.api.ShippingQuote
import org.stuvvion.stuvcommerce.carts.api.CartLineSnapshot
import org.stuvvion.stuvcommerce.carts.api.CartSnapshot
import org.stuvvion.stuvcommerce.carts.api.CartsApi
import org.stuvvion.stuvcommerce.customers.api.CustomerRef
import org.stuvvion.stuvcommerce.customers.api.CustomersApi
import org.stuvvion.stuvcommerce.customers.api.SavedAddress
import org.stuvvion.stuvcommerce.orders.api.OrderSummary
import org.stuvvion.stuvcommerce.orders.api.OrdersApi
import org.stuvvion.stuvcommerce.orders.api.PricedLine
import org.stuvvion.stuvcommerce.outbox.api.OutboxApi
import org.stuvvion.stuvcommerce.payments.api.ChargeResult
import org.stuvvion.stuvcommerce.payments.api.PaymentsApi
import org.stuvvion.stuvcommerce.saga.application.port.output.SagaRepository
import org.stuvvion.stuvcommerce.saga.application.port.output.SagaStepHandler
import org.stuvvion.stuvcommerce.saga.application.port.output.StepLogEntry
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.saga.domain.model.SagaLine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaState
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStatus
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStep
import org.stuvvion.stuvcommerce.saga.domain.model.StepResult
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.UnauthenticatedException

class MutableClock(private var now: Instant = Instant.parse("2026-11-25T10:00:00Z")) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now
    fun advance(d: Duration) { now = now.plus(d) }
}

class ImmediateTx : TransactionRunner { override suspend fun <T> inTransaction(block: suspend () -> T): T = block() }

data class Ev(val org: UUID, val aggregate: UUID, val type: String, val payload: String)

class RecordingOutbox : OutboxApi {
    val events: MutableList<Ev> = mutableListOf()
    override suspend fun append(organizationId: UUID, aggregateId: UUID, type: String, payload: String) { events += Ev(organizationId, aggregateId, type, payload) }
}

class InMemorySagaRepository : SagaRepository {
    val sagas: MutableMap<UUID, SagaState> = LinkedHashMap()
    val logs: MutableList<Pair<UUID, StepLogEntry>> = mutableListOf()
    var failNextUpdate = false

    override suspend fun insertIfAbsent(state: SagaState): Pair<SagaState, Boolean> {
        val existing = sagas.values.firstOrNull { x -> x.organizationId == state.organizationId && x.idempotencyKey == state.idempotencyKey }
        if (existing != null) return Pair(existing, false)
        sagas[state.id] = state
        return Pair(state, true)
    }
    override suspend fun find(org: UUID, id: UUID) = sagas[id]?.takeIf { it.organizationId == org }
    override suspend fun findDue(now: Instant, limit: Int) =
        sagas.values.filter { (it.status == SagaStatus.RUNNING || it.status == SagaStatus.COMPENSATING) && it.nextAttemptAt <= now }.map { it.id }.take(limit)
    override suspend fun claim(id: UUID, now: Instant, leaseUntil: Instant): SagaState? {
        val s = sagas[id] ?: return null
        if ((s.status != SagaStatus.RUNNING && s.status != SagaStatus.COMPENSATING) || s.nextAttemptAt > now) return null
        return s.copy(nextAttemptAt = leaseUntil, version = s.version + 1).also { sagas[id] = it }
    }
    override suspend fun update(state: SagaState): Boolean {
        if (failNextUpdate) { failNextUpdate = false; return false }
        val cur = sagas[state.id] ?: return false
        if (cur.version != state.version) return false
        sagas[state.id] = state.copy(version = state.version + 1)
        return true
    }
    override suspend fun appendLog(sagaId: UUID, step: String, direction: String, outcome: String, detail: String?, at: Instant) {
        logs += sagaId to StepLogEntry(step, direction, outcome, detail, at)
    }
    override suspend fun history(org: UUID, id: UUID) = logs.filter { it.first == id }.map { it.second }
    override suspend fun stuck(org: UUID, limit: Int) = sagas.values.filter { it.organizationId == org && it.status == SagaStatus.MANUAL_INTERVENTION }.take(limit)
}

/** Handler guionizable: cada llamada consume el siguiente resultado de la lista (el último se repite). */
class ScriptedHandler(override val step: SagaStep, private val calls: MutableList<String>) : SagaStepHandler {
    var execute: MutableList<StepResult> = mutableListOf(StepResult.Done)
    var compensate: MutableList<StepResult> = mutableListOf(StepResult.Done)
    var throwOnExecute: Exception? = null
    private fun next(l: MutableList<StepResult>) = if (l.size > 1) l.removeAt(0) else l[0]
    override suspend fun execute(saga: SagaState): StepResult { calls += "exec:$step"; throwOnExecute?.let { throw it }; return next(execute) }
    override suspend fun compensate(saga: SagaState): StepResult { calls += "comp:$step"; return next(compensate) }
}

class FakeOrdersApi : OrdersApi {
    var count = 0L
    override suspend fun createPending(organizationId: UUID, ref: UUID, customerEmail: String, currency: String, lines: List<PricedLine>, customerId: UUID?, charges: OrderCharges, tender: org.stuvvion.stuvcommerce.shared.domain.Tender?) = OrderSummary(UUID.randomUUID(), 0, currency, "PENDING")
    override suspend fun summary(organizationId: UUID, ref: UUID): OrderSummary? = null
    override suspend fun confirm(organizationId: UUID, ref: UUID) {}
    override suspend fun cancel(organizationId: UUID, ref: UUID, reason: String) {}
    override suspend fun countSince(organizationId: UUID, since: Instant) = count
}

class FakePaymentsApi : PaymentsApi {
    var ready = true
    override suspend fun ready(organizationId: UUID) = ready
    override suspend fun charge(organizationId: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, paymentToken: String, customerEmail: String, taxed: List<org.stuvvion.stuvcommerce.shared.domain.TaxedAmount>): ChargeResult = ChargeResult.Captured("t")
    override suspend fun recordOffline(organizationId: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, method: org.stuvvion.stuvcommerce.shared.domain.Tender): ChargeResult = ChargeResult.Captured("pos")
    override suspend fun refund(organizationId: UUID, ref: UUID) = true
}

/** Carrito de un solo uso con contenido fijo; anota lo que se le pide. */
class FakeCartsApi(var snapshot: CartSnapshot = CartSnapshot("USD", listOf(CartLineSnapshot("SKU-1", 2, "Café", 1000)))) : CartsApi {
    val calls = mutableListOf<String>()
    override suspend fun snapshot(organizationId: UUID, cartId: UUID, customerId: UUID?) = snapshot
    override suspend fun beginCheckout(organizationId: UUID, cartId: UUID, customerId: UUID?, checkoutId: UUID): CartSnapshot { calls += "begin"; return snapshot }
    override suspend fun reopen(organizationId: UUID, checkoutId: UUID) { calls += "reopen" }
    override suspend fun convert(organizationId: UUID, checkoutId: UUID) { calls += "convert" }
}

class FakeCustomersApi : CustomersApi {
    override suspend fun reminderContact(organizationId: java.util.UUID, customerId: java.util.UUID): org.stuvvion.stuvcommerce.customers.api.CustomerRef? = null
    val sessions = mutableMapOf<String, CustomerRef>()
    val addresses = mutableMapOf<UUID, SavedAddress>()
    override suspend fun authenticate(organizationId: UUID, token: String?): CustomerRef? =
        if (token == null) null else sessions[token] ?: throw UnauthenticatedException("session expired")
    override suspend fun address(organizationId: UUID, customerId: UUID, addressId: UUID) = addresses[addressId]
    override suspend fun recordGuest(organizationId: UUID, email: String, name: String) {}
}

class FakeCatalogApi : CatalogApi {
    val products = mutableMapOf("SKU-1" to SellableProduct("SKU-1", "Café", 1000, "USD"))
    override suspend fun sellable(organizationId: UUID, sku: String) = products[sku]
}

class FakeShippingApi : ShippingApi {
    var quote = ShippingQuote(false, emptyList())
    override suspend fun quote(organizationId: UUID, currency: String, country: String, city: String, orderCents: Long) = quote
    override suspend fun create(organizationId: UUID, ref: UUID, orderId: UUID, address: ShippingAddress) {}
    override suspend fun cancel(organizationId: UUID, ref: UUID) {}
    override suspend fun update(organizationId: UUID, ref: UUID, update: ShipmentUpdate) {}
    override suspend fun forOrders(organizationId: UUID, orderIds: Collection<UUID>) = emptyMap<UUID, ShipmentView>()
}

class FakePromotionsApi : PromotionsApi {
    var result: DiscountResult = DiscountResult.Rejected(DiscountIssue.UNKNOWN)
    val calls = mutableListOf<String>()
    override suspend fun evaluate(organizationId: UUID, code: String, currency: String, subtotalCents: Long, customerEmail: String?) = result
    override suspend fun redeem(organizationId: UUID, ref: UUID, code: String, customerEmail: String) { calls += "redeem:$code" }
    override suspend fun release(organizationId: UUID, ref: UUID) { calls += "release" }
}

val ORG: UUID = UUID.fromString("11111111-1111-1111-1111-111111111111")

fun newSaga(clock: Clock, id: UUID = UUID.randomUUID(), key: String = "idem-key-0001") = SagaState(
    id, ORG, key, SagaStatus.RUNNING, 0, 0, clock.instant(), null, null, "a@b.co", "USD", "tok_ok",
    SagaAddress("N", "L1", "C", "P", "ES"), listOf(SagaLine("SKU-1", 2, "Café", 1000)), 0, clock.instant(), clock.instant(),
)

object NoGiftCards : GiftCardsApi {
    override suspend fun balance(organizationId: UUID, code: String, currency: String) = GiftCardBalance.Rejected(GiftCardIssue.UNKNOWN)
    override suspend fun redeem(organizationId: UUID, ref: UUID, code: String, currency: String, amountCents: Long) = error("no gift cards here")
    override suspend fun release(organizationId: UUID, ref: UUID) = Unit
}

object NoTrade : org.stuvvion.stuvcommerce.customers.api.TradeApi {
    override suspend fun terms(organizationId: UUID, customerId: UUID): org.stuvvion.stuvcommerce.customers.api.TradeTerms? = null
    override suspend fun charge(organizationId: UUID, ref: UUID, customerId: UUID, currency: String, amountCents: Long) = error("no trade accounts here")
    override suspend fun release(organizationId: UUID, ref: UUID) = Unit
}
