package org.stuvvion.stuvcommerce.payments.application.service

import org.stuvvion.stuvcommerce.shared.domain.TaxedAmount
import org.stuvvion.stuvcommerce.shared.domain.Tender
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.payments.api.ChargeResult
import org.stuvvion.stuvcommerce.payments.api.PaymentsApi
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayCharge
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayRefundOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentRepository
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction
import org.stuvvion.stuvcommerce.payments.domain.model.Payment
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentSettlement
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentStatus

/**
 * Cobro seguro con pasarelas SIN clave de idempotencia (Nuvei/Paymentez no la tiene): el intento se guarda como enviado antes de llamar. Si la respuesta
 * se pierde, el pago queda PENDING y solo se resuelve consultando la transacción, con el aviso de la pasarela o por una persona; nunca reenviando.
 */
class PaymentService(private val gateway: PaymentGateway, private val repo: PaymentRepository, private val clock: Clock) : PaymentsApi {

    override suspend fun ready(organizationId: UUID): Boolean = gateway.ready(organizationId)

    override suspend fun charge(organizationId: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, paymentToken: String, customerEmail: String, taxed: List<TaxedAmount>): ChargeResult {
        // Un importe 0 no se envía a la pasarela, pero el pedido sí necesita constancia del pago.
        val p = repo.insertIfAbsent(organizationId, ref, orderId, amountCents, currency, now())
        if (p.status != PaymentStatus.PENDING) return p.asResult()
        if (amountCents == 0L) return settle(p, PaymentStatus.CAPTURED, "free", null)
        if (!repo.claimSend(organizationId, p.id, now())) return confirm(p)
        return when (val o = gateway.capture(GatewayCharge(organizationId, p.id, amountCents, currency, paymentToken, customerEmail, taxed))) {
            is GatewayOutcome.Captured -> settle(p, PaymentStatus.CAPTURED, o.gatewayRef, null)
            is GatewayOutcome.Declined -> settle(p, PaymentStatus.DECLINED, o.gatewayRef, o.reason)
            is GatewayOutcome.NotProcessed -> { repo.releaseSend(organizationId, p.id, now()); ChargeResult.Unavailable(o.reason) }
            is GatewayOutcome.Redirect -> { repo.setRedirect(organizationId, p.id, o.gatewayRef, o.url, now()); ChargeResult.AwaitingBuyer }
            is GatewayOutcome.Unknown -> { repo.transition(organizationId, p.id, PaymentStatus.PENDING, PaymentStatus.PENDING, o.gatewayRef, o.reason, now()); ChargeResult.Unconfirmed }
        }
    }

    override suspend fun redirectUrl(organizationId: UUID, ref: UUID): String? =
        repo.find(organizationId, ref)?.takeIf { it.status == PaymentStatus.PENDING }?.redirectUrl

    override suspend fun recordOffline(organizationId: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, method: Tender): ChargeResult {
        val p = repo.insertIfAbsent(organizationId, ref, orderId, amountCents, currency, now())
        return if (p.status == PaymentStatus.PENDING) settle(p, PaymentStatus.CAPTURED, OFFLINE + method.name, null) else p.asResult()
    }

    override suspend fun refund(organizationId: UUID, ref: UUID): Boolean {
        val p = repo.find(organizationId, ref) ?: return true // nunca se cobró: nada que devolver
        return when (p.status) {
            PaymentStatus.CAPTURED -> {
                // Lo cobrado en el mostrador se devuelve en mano: aquí solo queda constancia.
                val done = p.amountCents == 0L || p.gatewayRef!!.startsWith(OFFLINE) || gateway.refund(organizationId, p.gatewayRef!!) is GatewayRefundOutcome.Refunded
                if (done) repo.transition(organizationId, p.id, PaymentStatus.CAPTURED, PaymentStatus.REFUNDED, p.gatewayRef, null, now())
                done
            }
            PaymentStatus.PENDING -> !p.sent       // enviado y sin confirmar: no se puede dar por no cobrado
            PaymentStatus.REVIEW -> false           // lo resuelve una persona en la pasarela; su aviso lo pasa a REFUNDED
            PaymentStatus.DECLINED, PaymentStatus.REFUNDED -> true
        }
    }

    /** Aplica el estado real de una transacción. Devuelve el pago vigente y si cambió de estado. */
    suspend fun apply(p: Payment, t: GatewayTransaction): Pair<Payment, Boolean> {
        val change = PaymentSettlement.decide(p, t) ?: return p to false
        val done = repo.transition(p.organizationId, p.id, p.status, change.status, change.gatewayRef, change.detail?.take(200), now())
        return repo.findById(p.organizationId, p.id)!! to done
    }

    /** Ya se envió antes: solo se consulta. Sin id de transacción no hay nada que consultar y toca esperar el aviso. */
    private suspend fun confirm(p: Payment): ChargeResult {
        val current = repo.findById(p.organizationId, p.id)!!
        if (current.status != PaymentStatus.PENDING) return current.asResult()
        val ref = current.gatewayRef ?: return ChargeResult.Unconfirmed
        if (current.redirectUrl != null) return awaitBuyer(current, ref)
        val t = gateway.transaction(p.organizationId, ref) ?: return ChargeResult.Unconfirmed
        return apply(current, t).first.asResult()
    }

    /** Pasado el plazo se anula el cobro antes de dar la compra por perdida; si el comprador alcanzó a pagar, la consulta lo dice. */
    private suspend fun awaitBuyer(p: Payment, ref: String): ChargeResult {
        var t = gateway.transaction(p.organizationId, ref)
        if ((t == null || t.state == GatewayTransaction.State.PENDING) && now().isAfter(p.createdAt.plus(BUYER_WINDOW))) {
            gateway.abandon(p.organizationId, ref)
            t = gateway.transaction(p.organizationId, ref)
        }
        if (t == null || t.state == GatewayTransaction.State.PENDING) return ChargeResult.AwaitingBuyer
        return apply(p, t).first.asResult()
    }

    private suspend fun settle(p: Payment, to: PaymentStatus, gatewayRef: String?, detail: String?): ChargeResult {
        repo.transition(p.organizationId, p.id, PaymentStatus.PENDING, to, gatewayRef, detail?.take(200), now())
        return repo.findById(p.organizationId, p.id)!!.asResult()
    }

    private companion object {
        const val OFFLINE = "pos:"
        val BUYER_WINDOW: Duration = Duration.ofMinutes(30)
    }

    private fun now(): Instant = clock.instant()

    private fun Payment.asResult(): ChargeResult = when (status) {
        PaymentStatus.CAPTURED -> ChargeResult.Captured(gatewayRef ?: "")
        PaymentStatus.DECLINED -> ChargeResult.Declined(detail ?: "declined")
        PaymentStatus.REFUNDED -> ChargeResult.Declined("refunded")   // el dinero ya volvió al comprador: el pedido no puede darse por pagado
        PaymentStatus.PENDING, PaymentStatus.REVIEW -> ChargeResult.Unconfirmed
    }
}
