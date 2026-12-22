package org.stuvvion.stuvcommerce.saga

import java.time.Duration
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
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
    private val gate = object : EntitlementsGate { override suspend fun forOrganization(organizationId: UUID) = ent }
    private val orchestrator = SagaOrchestrator(
        repo, SagaStep.entries.map { ScriptedHandler(it, calls) }, RecordingOutbox(), ImmediateTx(), clock,
        RetryPolicy(3, Duration.ofSeconds(2), Duration.ofSeconds(30)), Duration.ofSeconds(60),
    )
    private val service = CheckoutService(repo, orchestrator, gate, orders, payments, carts, customers, ImmediateTx(), clock)

    private fun cmd(key: String = "idem-key-0001", qty: Int = 1) = CheckoutCommand(
        ORG, key, "buyer@example.com", "USD", listOf(SagaLine("SKU-1", qty)), SagaAddress("N", "L1", "C", "P", "ES"), "tok_ok",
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
        assertEquals(listOf(SagaLine("SKU-1", 2)), saga.lines)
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
}
