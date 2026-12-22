package org.stuvvion.stuvcommerce.payments.adapter.output.gateway

import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayCharge
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayRefundOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerification
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerifier
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction

/**
 * Pasarela SIMULADA para desarrollo y pruebas (commerce.payments.gateway=sandbox). NO cobra nada.
 * Tokens: `tok_ok` captura, `tok_declined` rechaza, `tok_down` simula caída antes de procesar, `tok_lost` cobra pero pierde la respuesta.
 */
class SandboxPaymentGateway : PaymentGateway, WebhookVerifier {
    private val transactions = ConcurrentHashMap<String, GatewayTransaction>()

    override suspend fun ready(organizationId: UUID) = true

    override suspend fun capture(charge: GatewayCharge): GatewayOutcome = when (charge.token) {
        "tok_ok" -> GatewayOutcome.Captured(record(charge))
        "tok_declined" -> GatewayOutcome.Declined("card_declined")
        "tok_down" -> GatewayOutcome.NotProcessed("gateway_unreachable")
        "tok_lost" -> GatewayOutcome.Unknown("response_lost", record(charge))
        else -> GatewayOutcome.Declined("invalid_token")
    }

    override suspend fun transaction(organizationId: UUID, gatewayRef: String): GatewayTransaction? = transactions[gatewayRef]

    override suspend fun refund(organizationId: UUID, gatewayRef: String): GatewayRefundOutcome = GatewayRefundOutcome.Refunded

    /** La pasarela simulada no envía avisos: cualquiera que llegue es falso. */
    override suspend fun verify(organizationId: UUID, body: String): WebhookVerification = WebhookVerification.Rejected

    private fun record(c: GatewayCharge): String = "sbx_${c.paymentId}".also { transactions[it] = GatewayTransaction(it, GatewayTransaction.State.CAPTURED, c.paymentId.toString(), c.amountCents, null) }
}
