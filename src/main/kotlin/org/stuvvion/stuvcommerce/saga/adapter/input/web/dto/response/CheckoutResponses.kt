package org.stuvvion.stuvcommerce.saga.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutView
import org.stuvvion.stuvcommerce.saga.application.port.output.StepLogEntry

data class CheckoutResponse(val id: UUID, val status: String, val failureReason: String?, val orderId: UUID?, val totalCents: Long?, val currency: String?)
data class StepLogResponse(val step: String, val direction: String, val outcome: String, val detail: String?, val at: Instant)

fun CheckoutView.toResponse() = CheckoutResponse(id, status, failureReason, orderId, totalCents, currency)
fun StepLogEntry.toResponse() = StepLogResponse(step, direction, outcome, detail, at)
