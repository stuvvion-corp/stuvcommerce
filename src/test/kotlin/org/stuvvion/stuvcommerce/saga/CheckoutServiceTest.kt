package org.stuvvion.stuvcommerce.saga

import org.stuvvion.stuvcommerce.support.NoTrade
import org.stuvvion.stuvcommerce.support.NoGiftCards
import org.stuvvion.stuvcommerce.invoicing.api.BuyerTaxData
import org.stuvvion.stuvcommerce.invoicing.api.InvoiceOffer
import org.stuvvion.stuvcommerce.invoicing.api.InvoicingApi
import org.stuvvion.stuvcommerce.invoicing.api.PaidOrder
import java.time.Duration
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import org.stuvvion.stuvcommerce.promotions.api.DiscountIssue
import org.stuvvion.stuvcommerce.promotions.api.DiscountResult
import org.stuvvion.stuvcommerce.saga.application.port.input.LineRequest
import org.stuvvion.stuvcommerce.saga.application.port.input.QuoteCommand
import org.stuvvion.stuvcommerce.saga.application.service.CheckoutPricer
import org.stuvvion.stuvcommerce.saga.domain.model.SagaTotals
import org.stuvvion.stuvcommerce.shipping.api.ShippingOption
import org.stuvvion.stuvcommerce.shipping.api.ShippingQuote
import org.stuvvion.stuvcommerce.support.FakeCatalogApi
import org.stuvvion.stuvcommerce.support.FakePromotionsApi
import org.stuvvion.stuvcommerce.support.FakeShippingApi
import org.stuvvion.stuvcommerce.customers.api.CustomerRef
import org.stuvvion.stuvcommerce.customers.api.SavedAddress
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.saga.application.port.input.CartCheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.service.CheckoutService
import org.stuvvion.stuvcommerce.saga.application.service.SagaOrchestrator
import org.stuvvion.stuvcommerce.saga.domain.model.RetryPolicy
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.saga.domain.model.SagaLine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStep
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.UnauthenticatedException
import org.stuvvion.stuvcommerce.support.FakeCartsApi
import org.stuvvion.stuvcommerce.support.FakeCustomersApi
import org.stuvvion.stuvcommerce.support.FakeOrdersApi
import org.stuvvion.stuvcommerce.support.FakePaymentsApi
import org.stuvvion.stuvcommerce.support.ImmediateTx
import org.stuvvion.stuvcommerce.support.InMemorySagaRepository
import org.stuvvion.stuvcommerce.support.MutableClock
import org.stuvvion.stuvcommerce.support.ORG
import org.stuvvion.stuvcommerce.support.RecordingOutbox
import org.stuvvion.stuvcommerce.support.ScriptedHandler

class CheckoutServiceTest {
    private val clock = MutableClock()
    private val repo = InMemorySagaRepository()
    private val calls = mutableListOf<String>()
    private var ent = OrgEntitlements(true, null, null)
    private val orders = FakeOrdersApi()
    private val payments = FakePaymentsApi()
    private val carts = FakeCartsApi()
    private val customers = FakeCustomersApi()
    private val catalog = FakeCatalogApi()
    private val shipping = FakeShippingApi()
    private val promotions = FakePromotionsApi()
    private val gate = object : EntitlementsGate { override suspend fun forOrganization(organizationId: UUID) = ent }
    private val orchestrator = SagaOrchestrator(
        repo, SagaStep.entries.map { ScriptedHandler(it, calls) }, RecordingOutbox(), ImmediateTx(), clock,
        RetryPolicy(3, Duration.ofSeconds(2), Duration.ofSeconds(30)), Duration.ofSeconds(60),
    )
    private val service = CheckoutService(repo, orchestrator, gate, orders, payments, carts, customers, catalog, promotions, CheckoutPricer(shipping, promotions, NoGiftCards), NoInvoicing, ImmediateTx(), clock, NoGiftCards, NoTrade)

    private fun cmd(key: String = "idem-key-0001", qty: Int = 1) = CheckoutCommand(
        ORG, key, "buyer@example.com", "USD", listOf(LineRequest("SKU-1", qty)), SagaAddress("N", "L1", "C", "P", "ES"), "tok_ok",
    )

    @Test fun `a repeated Idempotency-Key returns the same checkout and runs the saga once`() = runTest {
        val a = service.start(cmd())
        val b = service.start(cmd())
        assertEquals(a.id, b.id)
        assertEquals("COMPLETED", b.status)
        assertEquals(1, calls.count { it == "exec:RESERVE_STOCK" })
    }

    @Test fun `different keys create different checkouts`() = runTest {
        assertEquals(2, setOf(service.start(cmd("idem-key-0001")).id, service.start(cmd("idem-key-0002")).id).size)
    }

    @Test fun `an inactive subscription is rejected before anything is created`() = runTest {
        ent = OrgEntitlements.NONE
        assertFailsWith<EntitlementException> { service.start(cmd()) }
        assertEquals(0, repo.sagas.size)
    }

    @Test fun `the monthly order limit is enforced`() = runTest {
        ent = OrgEntitlements(true, null, 10)
        orders.count = 10
        assertFailsWith<EntitlementException> { service.start(cmd()) }
    }

    @Test fun `a replay of an existing checkout is still served when the quota is exhausted`() = runTest {
        ent = OrgEntitlements(true, null, 1)
        val first = service.start(cmd())
        orders.count = 1
        assertEquals(first.id, service.start(cmd()).id)
    }

    @Test fun `invalid input is rejected`() = runTest {
        assertFailsWith<InvalidInputException> { service.start(cmd(key = "short")) }
        assertFailsWith<InvalidInputException> { service.start(cmd(qty = 0)) }
    }

    private fun cart(total: Long = 2000, email: String? = "Buyer@Example.com", token: String? = null, saved: UUID? = null) = CartCheckoutCommand(
        ORG, "idem-cart-0001", UUID.randomUUID(), token, email, if (saved == null) SagaAddress("N", "L1", "C", "P", "EC") else null, saved, "tok_ok", total,
    )

    @Test fun `a cart checkout takes lines and currency from the server`() = runTest {
        assertEquals("COMPLETED", service.startFromCart(cart()).status)
        val saga = repo.sagas.values.single()
        assertEquals(listOf(SagaLine("SKU-1", 2, "Café", 1000)), saga.lines)
        assertEquals("USD", saga.currency)
        assertEquals("buyer@example.com", saga.customerEmail)
        assertEquals(null, saga.customerId)
    }

    @Test fun `a changed price stops the checkout before anything is created`() = runTest {
        assertFailsWith<ConflictException> { service.startFromCart(cart(total = 1999)) }
        assertEquals(0, repo.sagas.size)
    }

    @Test fun `a signed-in buyer uses the account email and a saved address`() = runTest {
        val buyer = CustomerRef(UUID.randomUUID(), "ana@example.com", "Ana")
        val address = UUID.randomUUID()
        customers.sessions["scs_ok"] = buyer
        customers.addresses[address] = SavedAddress("Ana", "Calle 1", "Quito", "170150", "EC")
        service.startFromCart(cart(email = "otra@example.com", token = "scs_ok", saved = address))
        val saga = repo.sagas.values.single()
        assertEquals("ana@example.com", saga.customerEmail)
        assertEquals(buyer.id, saga.customerId)
        assertEquals("Quito", saga.address.city)
    }

    @Test fun `an expired buyer session is rejected instead of buying as a guest`() = runTest {
        assertFailsWith<UnauthenticatedException> { service.startFromCart(cart(token = "scs_old")) }
        assertEquals(0, repo.sagas.size)
    }

    @Test fun `a store without payments configured cannot start a checkout`() = runTest {
        payments.ready = false
        assertFailsWith<ConflictException> { service.startFromCart(cart()) }
        assertFailsWith<ConflictException> { service.start(cmd()) }
        assertEquals(emptyList(), carts.calls)
    }

    private val courier = ShippingOption(UUID.randomUUID(), "Servientrega", 500, 1, 3)

    @Test fun `the total adds the chosen shipping and takes off the discount`() = runTest {
        shipping.quote = ShippingQuote(true, listOf(courier))
        promotions.result = DiscountResult.Applied("HOLA10", 200, false)
        service.startFromCart(cart(total = 2300).copy(shippingRateId = courier.id, discountCode = "hola10"))
        val saga = repo.sagas.values.single()
        assertEquals(SagaTotals(200, "HOLA10", 500, "Servientrega"), saga.totals)
        assertEquals(2300, saga.totals.totalOf(saga.lines))
        assertEquals(listOf("redeem:HOLA10"), promotions.calls)
    }

    @Test fun `a code that does not apply or a missing shipping choice stops the checkout, also without a cart`() = runTest {
        assertFailsWith<ConflictException> { service.start(cmd().copy(discountCode = "NADA")) }
        shipping.quote = ShippingQuote(true, listOf(courier))
        assertFailsWith<InvalidInputException> { service.start(cmd()) }
        assertFailsWith<ConflictException> { service.start(cmd().copy(shippingRateId = UUID.randomUUID())) }
        shipping.quote = ShippingQuote(true, emptyList())
        assertFailsWith<ConflictException> { service.startFromCart(cart()) }
        assertEquals(0, repo.sagas.size)
        assertEquals(emptyList(), promotions.calls)
    }

    @Test fun `a quote explains why a code does not apply instead of failing`() = runTest {
        shipping.quote = ShippingQuote(true, listOf(courier))
        promotions.result = DiscountResult.Rejected(DiscountIssue.EXPIRED)
        val quote = service.quote(QuoteCommand(ORG, UUID.randomUUID(), null, null, "EC", "Quito", null, "VIEJO"))
        assertEquals(listOf(DiscountIssue.EXPIRED, null, true, 2000L), listOf(quote.discountIssue, quote.shipping, quote.shippingRequired, quote.totalCents))
        promotions.result = DiscountResult.Applied("GRATIS", 0, true)
        val free = service.quote(QuoteCommand(ORG, UUID.randomUUID(), null, null, "EC", "Quito", courier.id, "GRATIS"))
        assertEquals(0L to 2000L, free.shipping!!.priceCents to free.totalCents)
    }

    @Test fun `only a free purchase may come without a card`() = runTest {
        assertFailsWith<InvalidInputException> { service.start(cmd().copy(paymentToken = "")) }
        promotions.result = DiscountResult.Applied("TODO", 1000, false)
        assertEquals("COMPLETED", service.start(cmd().copy(paymentToken = "", discountCode = "TODO")).status)
    }
}

private object NoInvoicing : InvoicingApi {
    override suspend fun offer(organizationId: UUID, currency: String, totalCents: Long) = InvoiceOffer(false, false)
    override suspend fun checkout(organizationId: UUID, ref: UUID, currency: String, totalCents: Long, buyer: BuyerTaxData?) = Unit
    override suspend fun orderPaid(organizationId: UUID, order: PaidOrder) = Unit
    override suspend fun orderRefunded(organizationId: UUID, orderId: UUID) = Unit
}
