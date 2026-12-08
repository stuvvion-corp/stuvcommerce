package org.stuvvion.stuvcommerce.payments.application.port.output

/** Puerto hacia la pasarela real. Los datos de tarjeta NUNCA llegan aquí: solo un token opaco generado por la pasarela en el navegador. */
interface PaymentGateway {
    suspend fun capture(idempotencyKey: String, amountCents: Long, currency: String, token: String): GatewayOutcome
    suspend fun refund(idempotencyKey: String, gatewayRef: String): GatewayRefundOutcome
}

sealed interface GatewayOutcome {
    data class Captured(val gatewayRef: String) : GatewayOutcome
    data class Declined(val reason: String) : GatewayOutcome
    data class Unavailable(val reason: String) : GatewayOutcome
}

sealed interface GatewayRefundOutcome {
    data object Refunded : GatewayRefundOutcome
    data class Unavailable(val reason: String) : GatewayRefundOutcome
}
