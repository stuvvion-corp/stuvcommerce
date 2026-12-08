package org.stuvvion.stuvcommerce.saga.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.saga.application.port.output.StepLogEntry
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.saga.domain.model.SagaLine

data class CheckoutCommand(
    val organizationId: UUID, val idempotencyKey: String, val customerEmail: String, val currency: String,
    val lines: List<SagaLine>, val address: SagaAddress, val paymentToken: String,
)

data class CheckoutView(val id: UUID, val status: String, val failureReason: String?, val orderId: UUID?, val totalCents: Long?, val currency: String?)

interface StartCheckout {
    suspend fun start(cmd: CheckoutCommand): CheckoutView
}
interface QueryCheckout {
    suspend fun get(organizationId: UUID, id: UUID): CheckoutView
}

interface ManageSagas {
    suspend fun stuck(organizationId: UUID, limit: Int): List<CheckoutView>
    suspend fun history(organizationId: UUID, id: UUID): List<StepLogEntry>
    suspend fun resume(organizationId: UUID, id: UUID): CheckoutView
}
