package org.stuvvion.stuvcommerce.payments.application.service

import java.time.Clock
import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.payments.api.PaymentOutcomeListener
import org.stuvvion.stuvcommerce.payments.application.port.input.HandleNuveiWebhook
import org.stuvvion.stuvcommerce.payments.application.port.input.ManagePayments
import org.stuvvion.stuvcommerce.payments.application.port.input.WebhookResult
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentRepository
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerification
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerifier
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction
import org.stuvvion.stuvcommerce.payments.domain.model.Payment
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentStatus
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

/**
 * Resuelve pagos cuyo resultado no llegó en la propia llamada. La firma del aviso no cubre importe ni estado, así que el aviso solo dice QUÉ transacción
 * mirar: su estado se consulta a la pasarela con las credenciales del comercio.
 */
class PaymentResolutionService(
    private val payments: PaymentService,
    private val repo: PaymentRepository,
    private val gateway: PaymentGateway,
    private val verifier: WebhookVerifier,
    private val listener: PaymentOutcomeListener,
    private val clock: Clock,
) : ManagePayments, HandleNuveiWebhook {

    override suspend fun handle(organizationId: UUID, body: String): WebhookResult {
        val transactionId = when (val v = verifier.verify(organizationId, body)) {
            WebhookVerification.Rejected -> return WebhookResult.REJECTED
            is WebhookVerification.Authentic -> v.transactionId
        }
        val t = gateway.transaction(organizationId, transactionId) ?: return WebhookResult.RETRY_LATER
        val payment = t.paymentId()?.let { repo.findById(organizationId, it) } ?: return WebhookResult.ACCEPTED // cobro ajeno a la tienda (otro uso de la misma cuenta)
        applyAndNotify(payment, t)
        return WebhookResult.ACCEPTED
    }

    override suspend fun list(organizationId: UUID, status: PaymentStatus?, limit: Int, before: Instant?): List<Payment> =
        repo.list(organizationId, status, limit.coerceIn(1, 200), before)

    override suspend fun confirmWithTransaction(organizationId: UUID, paymentId: UUID, transactionId: String): Payment {
        val payment = pending(organizationId, paymentId)
        val id = transactionId.trim()
        if (!TRANSACTION.matches(id)) throw InvalidInputException("invalid transaction id")
        val t = gateway.transaction(organizationId, id) ?: throw NotFoundException("transaction not found at the gateway")
        if (t.paymentId() != payment.id) throw ConflictException("that transaction belongs to another payment")
        if (t.state == GatewayTransaction.State.PENDING) throw ConflictException("the gateway has not decided on this transaction yet")
        return applyAndNotify(payment, t)
    }

    override suspend fun markNotCharged(organizationId: UUID, paymentId: UUID): Payment {
        val payment = pending(organizationId, paymentId)
        // Con id de transacción hay algo que consultar: manda la pasarela, no la persona.
        if (payment.gatewayRef != null) throw ConflictException("this payment has a transaction at the gateway; confirm it with its id")
        if (!repo.transition(organizationId, payment.id, PaymentStatus.PENDING, PaymentStatus.DECLINED, null, "not_charged_confirmed_by_owner", clock.instant()))
            throw ConflictException("the payment was resolved meanwhile")
        listener.onPaymentResolved(organizationId, payment.ref)
        return repo.findById(organizationId, paymentId)!!
    }

    private suspend fun pending(org: UUID, id: UUID): Payment {
        val p = repo.findById(org, id) ?: throw NotFoundException("payment not found")
        if (p.status != PaymentStatus.PENDING || !p.sent) throw ConflictException("the payment is not awaiting confirmation")
        return p
    }

    private suspend fun applyAndNotify(p: Payment, t: GatewayTransaction): Payment {
        val (current, changed) = payments.apply(p, t)
        if (changed && (current.status == PaymentStatus.CAPTURED || current.status == PaymentStatus.DECLINED || current.status == PaymentStatus.REFUNDED)) listener.onPaymentResolved(p.organizationId, p.ref)
        return current
    }

    private fun GatewayTransaction.paymentId(): UUID? = reference?.let { runCatching { UUID.fromString(it) }.getOrNull() }

    private companion object { val TRANSACTION = Regex("^[A-Za-z0-9_-]{1,64}$") }
}
