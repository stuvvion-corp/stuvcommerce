package org.stuvvion.stuvcommerce.saga

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import org.stuvvion.stuvcommerce.saga.domain.model.RetryPolicy
import org.stuvvion.stuvcommerce.saga.domain.model.SagaMachine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStatus
import org.stuvvion.stuvcommerce.support.MutableClock
import org.stuvvion.stuvcommerce.support.newSaga

class SagaMachineTest {
    private val clock = MutableClock()
    private val lease = Duration.ofSeconds(60)

    @Test fun `backoff is exponential and capped`() {
        val p = RetryPolicy(10, Duration.ofSeconds(2), Duration.ofSeconds(30))
        assertEquals(listOf(2L, 4L, 8L, 16L, 30L, 30L), (1..6).map { p.delay(it).seconds })
    }

    @Test fun `forward steps advance the cursor and the last one completes`() {
        var s = newSaga(clock)
        repeat(SagaMachine.steps.size) { s = SagaMachine.forwardDone(s, clock.instant(), lease) }
        assertEquals(SagaStatus.COMPLETED, s.status)
        assertEquals(SagaMachine.steps.size, s.cursor)
    }

    @Test fun `payment token is dropped once the charge step is done`() {
        var s = newSaga(clock)
        s = SagaMachine.forwardDone(s, clock.instant(), lease)      // RESERVE
        s = SagaMachine.forwardDone(s, clock.instant(), lease)      // ORDER
        assertEquals("tok_ok", s.paymentToken)
        s = SagaMachine.forwardDone(s, clock.instant(), lease)      // CHARGE
        assertNull(s.paymentToken)
    }

    @Test fun `failure at step i compensates steps i down to 0`() {
        var s = newSaga(clock).copy(cursor = 2)                     // falla CHARGE (índice 2)
        s = SagaMachine.forwardFailed(s, "payment_declined", clock.instant(), lease)
        assertEquals(SagaStatus.COMPENSATING, s.status)
        assertEquals(3, s.cursor)
        repeat(2) { s = SagaMachine.compensationDone(s, clock.instant(), lease); assertEquals(SagaStatus.COMPENSATING, s.status) }
        s = SagaMachine.compensationDone(s, clock.instant(), lease)
        assertEquals(SagaStatus.COMPENSATED, s.status)
        assertEquals(0, s.cursor)
    }

    @Test fun `retries are exhausted into manual intervention remembering the direction`() {
        val p = RetryPolicy(3, Duration.ofSeconds(1), Duration.ofSeconds(10))
        var s = newSaga(clock).copy(status = SagaStatus.COMPENSATING, cursor = 2)
        repeat(3) { s = SagaMachine.retry(s, "x", clock.instant(), p) }
        assertEquals(SagaStatus.MANUAL_INTERVENTION, s.status)
        assertEquals(SagaStatus.COMPENSATING, s.resumeStatus)
        val r = SagaMachine.resume(s, clock.instant())
        assertEquals(SagaStatus.COMPENSATING, r.status)
        assertEquals(0, r.attempts)
    }

    @Test fun `resume rejects sagas that are not stuck`() {
        assertFailsWith<IllegalArgumentException> { SagaMachine.resume(newSaga(clock), clock.instant()) }
    }
}
