package org.stuvvion.stuvcommerce.saga

import java.time.Duration
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.service.CheckoutService
import org.stuvvion.stuvcommerce.saga.application.service.SagaOrchestrator
import org.stuvvion.stuvcommerce.saga.domain.model.RetryPolicy
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.saga.domain.model.SagaLine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStep
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.support.FakeOrdersApi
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
    private val gate = object : EntitlementsGate { override suspend fun forOrganization(organizationId: UUID) = ent }
    private val orchestrator = SagaOrchestrator(
        repo, SagaStep.entries.map { ScriptedHandler(it, calls) }, RecordingOutbox(), ImmediateTx(), clock,
        RetryPolicy(3, Duration.ofSeconds(2), Duration.ofSeconds(30)), Duration.ofSeconds(60),
    )
    private val service = CheckoutService(repo, orchestrator, gate, orders, clock)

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
}
