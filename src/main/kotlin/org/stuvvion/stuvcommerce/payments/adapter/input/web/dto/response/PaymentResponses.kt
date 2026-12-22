package org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.response

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.payments.application.port.input.StorefrontPaymentConfig
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiAccount
import org.stuvvion.stuvcommerce.payments.domain.model.Payment

/** `checkoutId` permite abrir la compra; `sent` indica si llegó a enviarse a la pasarela. */
data class PaymentResponse(
    val id: UUID, val checkoutId: UUID, val orderId: UUID, val amountCents: Long, val currency: String, val status: String, val sent: Boolean, val transactionId: String?, val detail: String?, val createdAt: Instant,
)
data class PaymentPageResponse(val items: List<PaymentResponse>, val nextBefore: Instant?)

/** Sin claves de servidor. `webhookPath` es la ruta que el comercio registra en Nuvei. */
data class NuveiAccountResponse(
    val configured: Boolean, val environment: String?, val appCode: String?, val clientAppCode: String?, val clientAppKey: String?, val vatPercent: BigDecimal?, val enabled: Boolean, val webhookPath: String, val updatedAt: Instant?,
)
data class StorefrontPaymentConfigResponse(val provider: String, val environment: String?, val clientAppCode: String?, val clientAppKey: String?)

fun Payment.toResponse() = PaymentResponse(id, ref, orderId, amountCents, currency, status.name, sent, gatewayRef, detail, createdAt)
fun NuveiAccount?.toResponse(organizationId: UUID) = NuveiAccountResponse(
    this != null, this?.environment?.name, this?.appCode, this?.clientAppCode, this?.clientAppKey, this?.vatPercent, this?.enabled == true, "/webhooks/nuvei/$organizationId", this?.updatedAt,
)
fun StorefrontPaymentConfig.toResponse() = StorefrontPaymentConfigResponse(provider, environment, clientAppCode, clientAppKey)
