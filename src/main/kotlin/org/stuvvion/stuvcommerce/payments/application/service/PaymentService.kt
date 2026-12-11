package org.stuvvion.stuvcommerce.payments.application.service

import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.payments.api.ChargeResult
import org.stuvvion.stuvcommerce.payments.api.PaymentsApi
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayRefundOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentRecord
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentRepository

class PaymentService(private val gateway: PaymentGateway, private val repo: PaymentRepository, private val clock: Clock) : PaymentsApi {

    override suspend fun charge(organizationId: UUID, ref: UUID, orderId: UUID, amountCents: Long, currency: String, paymentToken: String): ChargeResult {
        // Reintento tras un fallo posterior a la captura: el resultado ya está guardado, no se vuelve a cobrar.
        repo.find(organizationId, ref)?.let { return it.asResult() }
        // La clave de idempotencia ante la pasarela es la ref: si caímos entre capturar y guardar, el reintento recupera el MISMO cobro.
        return when (val o = gateway.capture("$organizationId:$ref", amountCents, currency, paymentToken)) {
            is GatewayOutcome.Captured -> repo.insertIfAbsent(organizationId, ref, orderId, amountCents, currency, "CAPTURED", o.gatewayRef, null, clock.instant()).asResult()
            is GatewayOutcome.Declined -> repo.insertIfAbsent(organizationId, ref, orderId, amountCents, currency, "DECLINED", null, o.reason.take(200), clock.instant()).asResult()
            is GatewayOutcome.Unavailable -> ChargeResult.Unavailable(o.reason)
        }
    }

    override suspend fun refund(organizationId: UUID, ref: UUID): Boolean {
        val p = repo.find(organizationId, ref) ?: return true // nunca se cobró: nada que devolver
        return when (p.status) {
            "CAPTURED" -> when (gateway.refund("refund:$organizationId:$ref", p.gatewayRef!!)) {
                is GatewayRefundOutcome.Refunded -> { repo.markRefunded(organizationId, ref, clock.instant()); true }
                is GatewayRefundOutcome.Unavailable -> false
            }
            else -> true // DECLINED o ya REFUNDED
        }
    }

    private fun PaymentRecord.asResult(): ChargeResult = when (status) {
        "CAPTURED", "REFUNDED" -> ChargeResult.Captured(gatewayRef ?: "")
        else -> ChargeResult.Declined(detail ?: "declined")
    }
}
