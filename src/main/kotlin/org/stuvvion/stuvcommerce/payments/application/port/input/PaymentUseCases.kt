package org.stuvvion.stuvcommerce.payments.application.port.input

import org.stuvvion.stuvcommerce.payments.domain.model.GatewayIntegration
import org.stuvvion.stuvcommerce.payments.domain.model.IntegrationSettings
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiAccount
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiEnvironment
import org.stuvvion.stuvcommerce.payments.domain.model.Payment
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentStatus

interface ManagePayments {
    suspend fun list(organizationId: UUID, status: PaymentStatus?, limit: Int, before: Instant?): List<Payment>
    /** Resuelve un pago sin confirmar con el id de transacción que se ve en el panel de la pasarela. El estado se consulta a la pasarela, no se acepta de quien llama. */
    suspend fun confirmWithTransaction(organizationId: UUID, paymentId: UUID, transactionId: String): Payment
    /** El comercio comprobó en el panel de la pasarela que ese cobro no existe: el pedido se cancela. */
    suspend fun markNotCharged(organizationId: UUID, paymentId: UUID): Payment
}

/** `appKey` null = conservar la guardada. */
data class NuveiAccountInput(
    val environment: NuveiEnvironment, val appCode: String, val appKey: String?, val clientAppCode: String, val clientAppKey: String, val vatPercent: BigDecimal, val enabled: Boolean,
)

interface ManageNuveiAccount {
    suspend fun account(organizationId: UUID): NuveiAccount?
    suspend fun save(organizationId: UUID, input: NuveiAccountInput): NuveiAccount
}

/** Lo que el navegador necesita para convertir la tarjeta en un token. Sin claves de servidor. */
data class StorefrontPaymentConfig(val provider: String, val environment: String?, val clientAppCode: String?, val clientAppKey: String?)

interface QueryPaymentConfig {
    suspend fun storefront(organizationId: UUID): StorefrontPaymentConfig?
}

enum class WebhookResult { ACCEPTED, REJECTED, RETRY_LATER }

interface HandleNuveiWebhook {
    suspend fun handle(organizationId: UUID, body: String): WebhookResult
}

interface ManageIntegrations {
    suspend fun list(organizationId: UUID): List<GatewayIntegration>
    suspend fun save(organizationId: UUID, provider: String, settings: IntegrationSettings): GatewayIntegration
}
