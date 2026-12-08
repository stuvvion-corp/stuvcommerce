package org.stuvvion.stuvcommerce.payments.adapter.output.gateway

import java.util.concurrent.ConcurrentHashMap
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayRefundOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway

/**
 * Pasarela SIMULADA para desarrollo y pruebas (commerce.payments.gateway=sandbox). NO cobra nada.
 * Tokens: `tok_ok` captura, `tok_declined` rechaza, `tok_down` simula caída. Respeta idempotencia por clave.
 * Para producción hay que escribir otro adaptador de [PaymentGateway] (Stripe, Nuvei, PayPal…) con la misma garantía de idempotencia.
 */
class SandboxPaymentGateway : PaymentGateway {
    private val captured = ConcurrentHashMap<String, String>()

    override suspend fun capture(idempotencyKey: String, amountCents: Long, currency: String, token: String): GatewayOutcome = when (token) {
        "tok_ok" -> GatewayOutcome.Captured(captured.computeIfAbsent(idempotencyKey) { "sbx_${it.hashCode().toUInt()}" })
        "tok_declined" -> GatewayOutcome.Declined("card_declined")
        "tok_down" -> GatewayOutcome.Unavailable("gateway_unreachable")
        else -> GatewayOutcome.Declined("invalid_token")
    }

    override suspend fun refund(idempotencyKey: String, gatewayRef: String): GatewayRefundOutcome = GatewayRefundOutcome.Refunded
}
