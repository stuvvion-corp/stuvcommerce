package org.stuvvion.stuvcommerce.saga

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.stuvvion.stuvcommerce.outbox.api.EventTypes
import org.stuvvion.stuvcommerce.saga.application.service.SagaOrchestrator
import org.stuvvion.stuvcommerce.saga.domain.model.RetryPolicy
import org.stuvvion.stuvcommerce.saga.domain.model.SagaMachine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStatus
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStep
import org.stuvvion.stuvcommerce.saga.domain.model.StepResult
import org.stuvvion.stuvcommerce.support.ImmediateTx
import org.stuvvion.stuvcommerce.support.InMemorySagaRepository
import org.stuvvion.stuvcommerce.support.MutableClock
import org.stuvvion.stuvcommerce.support.RecordingOutbox
import org.stuvvion.stuvcommerce.support.ScriptedHandler
import org.stuvvion.stuvcommerce.support.newSaga

class SagaOrchestratorTest {
    private val clock = MutableClock()
    private val repo = InMemorySagaRepository()
    private val outbox = RecordingOutbox()
    private val calls = mutableListOf<String>()
    private val handlers = SagaStep.entries.associateWith { ScriptedHandler(it, calls) }
    private val lease = Duration.ofSeconds(60)
    private fun orchestrator(maxAttempts: Int = 3) =
        SagaOrchestrator(repo, handlers.values.toList(), outbox, ImmediateTx(), clock, RetryPolicy(maxAttempts, Duration.ofSeconds(2), Duration.ofSeconds(30)), lease)

    private suspend fun seed() = newSaga(clock).also { repo.insertIfAbsent(it) }

    @Test fun `happy path completes, audits every step and emits exactly one completed event`() = runTest {
        val s = seed()
        orchestrator().run(s.id)
        val done = repo.sagas.getValue(s.id)
        assertEquals(SagaStatus.COMPLETED, done.status)
        assertNull(done.paymentToken)
        assertEquals(SagaStep.entries.map { "exec:$it" }, calls)
        assertEquals(5, repo.logs.size)
        assertEquals(listOf(EventTypes.CHECKOUT_COMPLETED), outbox.events.map { it.type })
    }

    @Test fun `declined payment compensates in reverse order and emits a failed event`() = runTest {
        handlers.getValue(SagaStep.CHARGE_PAYMENT).execute = mutableListOf(StepResult.Fail("payment_declined"))
        val s = seed()
        orchestrator().run(s.id)
        val done = repo.sagas.getValue(s.id)
        assertEquals(SagaStatus.COMPENSATED, done.status)
        assertEquals("payment_declined", done.failureReason)
        assertEquals(
            listOf("exec:RESERVE_STOCK", "exec:CREATE_ORDER", "exec:CHARGE_PAYMENT", "comp:CHARGE_PAYMENT", "comp:CREATE_ORDER", "comp:RESERVE_STOCK"),
            calls,
        )
        assertEquals(listOf(EventTypes.CHECKOUT_FAILED), outbox.events.map { it.type })
        assertTrue(calls.none { it == "exec:CREATE_SHIPMENT" })
    }

    @Test fun `transient failure waits for backoff and then resumes from the same step`() = runTest {
        handlers.getValue(SagaStep.CHARGE_PAYMENT).execute = mutableListOf(StepResult.Retry("gateway"), StepResult.Done)
        val s = seed()
        val o = orchestrator()
        o.run(s.id)
        var cur = repo.sagas.getValue(s.id)
        assertEquals(SagaStatus.RUNNING, cur.status); assertEquals(2, cur.cursor); assertEquals(1, cur.attempts)
        o.run(s.id)                                                   // aún no toca: el backoff no venció
        assertEquals(2, repo.sagas.getValue(s.id).cursor)
        assertEquals(1, calls.count { it == "exec:CHARGE_PAYMENT" })
        clock.advance(Duration.ofSeconds(3))
        o.run(s.id)
        cur = repo.sagas.getValue(s.id)
        assertEquals(SagaStatus.COMPLETED, cur.status)
        assertEquals(1, calls.count { it == "exec:RESERVE_STOCK" })    // los pasos ya hechos NO se repiten
    }

    @Test fun `exhausted retries park the saga for a human and resume finishes it`() = runTest {
        handlers.getValue(SagaStep.CHARGE_PAYMENT).execute = mutableListOf(StepResult.Retry("gateway"))
        val s = seed()
        val o = orchestrator(maxAttempts = 3)
        repeat(3) { o.run(s.id); clock.advance(Duration.ofMinutes(10)) }
        val stuck = repo.sagas.getValue(s.id)
        assertEquals(SagaStatus.MANUAL_INTERVENTION, stuck.status)
        assertEquals(listOf(EventTypes.CHECKOUT_STUCK), outbox.events.map { it.type })
        handlers.getValue(SagaStep.CHARGE_PAYMENT).execute = mutableListOf(StepResult.Done)
        assertTrue(repo.update(SagaMachine.resume(stuck, clock.instant())))
        o.run(s.id)
        assertEquals(SagaStatus.COMPLETED, repo.sagas.getValue(s.id).status)
    }

    @Test fun `a crashed worker's lease expires and another instance finishes the saga`() = runTest {
        val s = seed()
        repo.claim(s.id, clock.instant(), clock.instant().plus(lease))   // worker que muere sin avanzar
        val o = orchestrator()
        o.run(s.id)
        assertTrue(calls.isEmpty())                                      // dentro del arrendamiento nadie más la toca
        clock.advance(lease.plusSeconds(1))
        o.run(s.id)
        assertEquals(SagaStatus.COMPLETED, repo.sagas.getValue(s.id).status)
    }

    @Test fun `a failing compensation is retried instead of being abandoned`() = runTest {
        handlers.getValue(SagaStep.CHARGE_PAYMENT).execute = mutableListOf(StepResult.Fail("payment_declined"))
        handlers.getValue(SagaStep.CREATE_ORDER).compensate = mutableListOf(StepResult.Retry("db"), StepResult.Done)
        val s = seed()
        val o = orchestrator(maxAttempts = 5)
        o.run(s.id)
        assertEquals(SagaStatus.COMPENSATING, repo.sagas.getValue(s.id).status)
        assertEquals(2, repo.sagas.getValue(s.id).cursor)              // faltan por compensar ORDER y RESERVE
        assertEquals(1, repo.sagas.getValue(s.id).attempts)
        clock.advance(Duration.ofSeconds(3))
        o.run(s.id)
        assertEquals(SagaStatus.COMPENSATED, repo.sagas.getValue(s.id).status)
        assertEquals(2, calls.count { it == "comp:CREATE_ORDER" })
        assertEquals(1, calls.count { it == "comp:RESERVE_STOCK" })
    }

    @Test fun `an unexpected exception becomes a retry and never leaks its message`() = runTest {
        handlers.getValue(SagaStep.RESERVE_STOCK).throwOnExecute = IllegalStateException("secret-card-4242")
        val s = seed()
        orchestrator().run(s.id)
        val cur = repo.sagas.getValue(s.id)
        assertEquals(1, cur.attempts)
        assertEquals("IllegalStateException", cur.failureReason)
        assertTrue(repo.logs.none { it.second.detail?.contains("4242") == true })
    }

    @Test fun `losing the lease stops the instance without running further steps`() = runTest {
        val s = seed()
        repo.failNextUpdate = true
        orchestrator().run(s.id)
        assertEquals(listOf("exec:RESERVE_STOCK"), calls)
        assertTrue(outbox.events.isEmpty())
    }
}
