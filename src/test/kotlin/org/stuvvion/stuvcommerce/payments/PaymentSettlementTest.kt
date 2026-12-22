package org.stuvvion.stuvcommerce.payments

import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction.State
import org.stuvvion.stuvcommerce.payments.domain.model.Payment
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentSettlement
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentStatus

class PaymentSettlementTest {
    private fun payment(status: PaymentStatus, ref: String? = null) =
        Payment(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1000, "USD", status, true, ref, null, Instant.EPOCH)
    private fun tx(state: State, amount: Long? = 1000, id: String = "PR-1") = GatewayTransaction(id, state, null, amount, "x")
    private fun decide(p: Payment, t: GatewayTransaction) = PaymentSettlement.decide(p, t)?.status

    @Test fun `an approved transaction for the exact amount captures a pending payment`() {
        assertEquals(PaymentStatus.CAPTURED, decide(payment(PaymentStatus.PENDING), tx(State.CAPTURED)))
        assertEquals(PaymentStatus.REVIEW, decide(payment(PaymentStatus.PENDING), tx(State.CAPTURED, 999)))
        assertEquals(PaymentStatus.REVIEW, decide(payment(PaymentStatus.PENDING), tx(State.CAPTURED, null)))
    }

    @Test fun `money taken when the order did not expect it goes to review`() {
        assertEquals(PaymentStatus.REVIEW, decide(payment(PaymentStatus.DECLINED), tx(State.CAPTURED)))
        assertEquals(PaymentStatus.REVIEW, decide(payment(PaymentStatus.CAPTURED, "PR-0"), tx(State.CAPTURED)))
    }

    @Test fun `repeated and undecided notifications change nothing`() {
        assertNull(decide(payment(PaymentStatus.CAPTURED, "PR-1"), tx(State.CAPTURED)))
        assertNull(decide(payment(PaymentStatus.PENDING), tx(State.PENDING)))
        assertNull(decide(payment(PaymentStatus.CAPTURED, "PR-1"), tx(State.DECLINED)))
        assertNull(decide(payment(PaymentStatus.REFUNDED, "PR-1"), tx(State.REFUNDED)))
    }

    @Test fun `a refund at the gateway is recorded only for its own transaction`() {
        assertEquals(PaymentStatus.REFUNDED, decide(payment(PaymentStatus.CAPTURED, "PR-1"), tx(State.REFUNDED)))
        assertEquals(PaymentStatus.REFUNDED, decide(payment(PaymentStatus.REVIEW, "PR-1"), tx(State.REFUNDED)))
        assertNull(decide(payment(PaymentStatus.CAPTURED, "PR-0"), tx(State.REFUNDED)))
        assertEquals(PaymentStatus.DECLINED, decide(payment(PaymentStatus.PENDING), tx(State.REFUNDED)))
    }
}
