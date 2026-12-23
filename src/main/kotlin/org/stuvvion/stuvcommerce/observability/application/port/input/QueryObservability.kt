package org.stuvvion.stuvcommerce.observability.application.port.input

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.observability.domain.model.ApiHealth
import org.stuvvion.stuvcommerce.observability.domain.model.Period
import org.stuvvion.stuvcommerce.observability.domain.model.RecordedRequest
import org.stuvvion.stuvcommerce.observability.domain.model.StatusRange
import org.stuvvion.stuvcommerce.payments.api.DeclineReason
import org.stuvvion.stuvcommerce.payments.api.NoticeHealth
import org.stuvvion.stuvcommerce.payments.api.PaymentTotals
import org.stuvvion.stuvcommerce.payments.api.PaymentsAwaitingPerson
import org.stuvvion.stuvcommerce.saga.api.CheckoutDuration
import org.stuvvion.stuvcommerce.saga.api.CheckoutFailure
import org.stuvvion.stuvcommerce.saga.api.CheckoutPoint
import org.stuvvion.stuvcommerce.saga.api.CheckoutTotals

data class Overview(
    val period: Period, val from: Instant, val checkouts: CheckoutTotals, val previousCheckouts: CheckoutTotals, val duration: CheckoutDuration,
    val series: List<CheckoutPoint>, val failures: List<CheckoutFailure>, val payments: PaymentTotals, val declines: List<DeclineReason>,
    val paymentsReady: Boolean, val stuckCheckouts: Long, val paymentsAwaiting: PaymentsAwaitingPerson, val notices: NoticeHealth, val api: ApiHealth,
)
data class RequestPage(val items: List<RecordedRequest>, val nextBefore: Long?)

interface QueryObservability {
    suspend fun overview(organizationId: UUID, period: Period): Overview
    suspend fun requests(organizationId: UUID, period: Period, status: StatusRange?, before: Long?, limit: Int): RequestPage
}
