package org.stuvvion.stuvcommerce.observability.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.observability.application.port.input.Overview
import org.stuvvion.stuvcommerce.observability.application.port.input.RequestPage
import org.stuvvion.stuvcommerce.observability.domain.model.ApiHealth
import org.stuvvion.stuvcommerce.payments.api.DeclineReason
import org.stuvvion.stuvcommerce.payments.api.NoticeHealth
import org.stuvvion.stuvcommerce.payments.api.PaymentTotals
import org.stuvvion.stuvcommerce.saga.api.CheckoutDuration
import org.stuvvion.stuvcommerce.saga.api.CheckoutFailure
import org.stuvvion.stuvcommerce.saga.api.CheckoutPoint
import org.stuvvion.stuvcommerce.saga.api.CheckoutTotals

/** Lo que necesita a una persona ahora mismo, sea de la fecha que sea. */
data class AttentionResponse(val paymentsReady: Boolean, val stuckCheckouts: Long, val unconfirmedPayments: Long, val paymentsInReview: Long)
data class ObservabilityOverviewResponse(
    val period: String, val from: Instant, val attention: AttentionResponse, val checkouts: CheckoutTotals, val previousCheckouts: CheckoutTotals,
    val duration: CheckoutDuration, val series: List<CheckoutPoint>, val failures: List<CheckoutFailure>,
    val payments: PaymentTotals, val declines: List<DeclineReason>, val notices: NoticeHealth, val api: ApiHealth,
)
data class RequestResponse(
    val id: Long, val requestId: UUID, val method: String, val route: String, val status: Int, val durationMs: Int, val errorCode: String?, val userAgent: String?, val createdAt: Instant,
)
data class RequestPageResponse(val items: List<RequestResponse>, val nextBefore: Long?)

fun Overview.toResponse() = ObservabilityOverviewResponse(
    period.key, from, AttentionResponse(paymentsReady, stuckCheckouts, paymentsAwaiting.unconfirmed, paymentsAwaiting.review), checkouts, previousCheckouts,
    duration, series, failures, payments, declines, notices, api,
)

fun RequestPage.toResponse() = RequestPageResponse(
    items.map { (id, r) -> RequestResponse(id, r.requestId, r.method, r.route, r.status, r.durationMs, r.errorCode, r.userAgent, r.createdAt) }, nextBefore,
)
