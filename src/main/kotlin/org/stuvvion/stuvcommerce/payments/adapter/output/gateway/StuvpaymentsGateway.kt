package org.stuvvion.stuvcommerce.payments.adapter.output.gateway

import java.time.Duration
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.coroutines.withTimeout
import org.slf4j.LoggerFactory
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayCharge
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayRefundOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.IntegrationDirectory
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerification
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerifier
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayIntegration
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction
import org.stuvvion.stuvcommerce.payments.domain.model.IntegrationField
import org.stuvvion.stuvcommerce.payments.domain.model.IntegrationSettings
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper

/**
 * Cobra a través de STUVVION PAYMENTS con la pasarela que el comercio conectó (Nuvei, PlacetoPay, PayPal o Stripe). El comprador paga en la
 * página de la pasarela: `GatewayCharge.token` es la dirección https a la que vuelve. Los avisos de las pasarelas los recibe Payments.
 */
class StuvpaymentsGateway(private val web: WebClient, baseUrl: String, private val token: suspend (Boolean) -> String) : PaymentGateway, WebhookVerifier, IntegrationDirectory {
    private val base = baseUrl.trimEnd('/')
    private val log = LoggerFactory.getLogger(javaClass)

    override suspend fun ready(organizationId: UUID): Boolean = list(organizationId).any { it.enabled }

    override suspend fun list(organizationId: UUID): List<GatewayIntegration> = call(HttpMethod.GET, organizationId, "integrations").toList().map(::integration)

    override suspend fun save(organizationId: UUID, provider: String, settings: IntegrationSettings): GatewayIntegration = try {
        integration(call(HttpMethod.PUT, organizationId, "integrations/$provider", settings))
    } catch (e: WebClientResponseException.BadRequest) {
        // El mensaje de Payments dice qué dato falta o está mal; nunca repite valores.
        throw InvalidInputException(runCatching { JSON.readTree(e.responseBodyAsString).path("message").stringValue() }.getOrDefault("invalid settings"))
    }

    private fun integration(n: JsonNode) = GatewayIntegration(
        n.path("provider").stringValue(), n.path("name").stringValue(), n.path("description").stringValue(), n.path("configured").asBoolean(false), n.path("enabled").asBoolean(false),
        n.path("displayName").stringValue(""), n.path("environment").stringValue(), n.path("callbackUrl").stringValue(),
        n.path("fields").toList().map { IntegrationField(it.path("name").stringValue(), it.path("label").stringValue(), it.path("hidden").asBoolean(false), it.path("hint").stringValue(""), it.path("value").stringValue("")) },
    )

    override suspend fun capture(charge: GatewayCharge): GatewayOutcome {
        if (!charge.token.startsWith("https://")) return GatewayOutcome.Declined("invalid_return_url")
        val rate = charge.taxed.maxByOrNull { it.grossCents }?.vatPercent ?: DEFAULT_VAT
        val body = mapOf(
            "reference" to charge.paymentId.toString(), "amountCents" to charge.amountCents, "vatPercent" to rate,
            "description" to "Compra en línea", "payerEmail" to charge.customerEmail, "returnUrl" to charge.token,
        )
        return try {
            val reply = call(HttpMethod.POST, charge.organizationId, "charges", body)
            GatewayOutcome.Redirect(charge.paymentId.toString(), reply.path("url").stringValue())
        } catch (e: CancellationException) {
            throw e
        } catch (e: WebClientResponseException.Conflict) {
            GatewayOutcome.Declined("payments_not_enabled")
        } catch (e: Exception) {
            // Repetir la petición devuelve el mismo cobro, y nadie ha pagado todavía: siempre es seguro reintentar.
            log.warn("stuvpayments charge not created: {}", e.javaClass.simpleName)
            GatewayOutcome.NotProcessed("stuvpayments_unavailable")
        }
    }

    override suspend fun transaction(organizationId: UUID, gatewayRef: String): GatewayTransaction? = quietly {
        val charge = call(HttpMethod.GET, organizationId, "charges/$gatewayRef")
        val state = when (charge.path("status").stringValue()) {
            "PAID" -> GatewayTransaction.State.CAPTURED
            "CANCELLED" -> GatewayTransaction.State.DECLINED
            "REFUNDED" -> GatewayTransaction.State.REFUNDED
            else -> GatewayTransaction.State.PENDING
        }
        GatewayTransaction(gatewayRef, state, gatewayRef, charge.path("amountCents").asLong(), null)
    }

    override suspend fun refund(organizationId: UUID, gatewayRef: String): GatewayRefundOutcome {
        val done = quietly { call(HttpMethod.POST, organizationId, "charges/$gatewayRef/refund").path("status").stringValue() == "REFUNDED" }
        return if (done == true) GatewayRefundOutcome.Refunded else GatewayRefundOutcome.Unavailable("refund_pending")
    }

    override suspend fun abandon(organizationId: UUID, gatewayRef: String) {
        quietly { call(HttpMethod.POST, organizationId, "charges/$gatewayRef/cancel") }
    }

    override suspend fun verify(organizationId: UUID, body: String): WebhookVerification = WebhookVerification.Rejected

    private suspend fun <T> quietly(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.warn("stuvpayments call failed: {}", e.javaClass.simpleName)
        null
    }

    private suspend fun call(method: HttpMethod, org: UUID, path: String, body: Any? = null): JsonNode {
        suspend fun send(bearer: String): String = withTimeout(TIMEOUT.toMillis()) {
            val request = web.method(method).uri("$base/api/v1/service/organizations/$org/$path").headers { it.setBearerAuth(bearer) }
            (if (body == null) request else request.contentType(MediaType.APPLICATION_JSON).bodyValue(body)).retrieve().bodyToMono(String::class.java).awaitSingle()
        }
        return JSON.readTree(
            try { send(token(false)) } catch (e: WebClientResponseException.Unauthorized) { send(token(true)) },
        )
    }

    private companion object {
        val JSON = JsonMapper()
        val TIMEOUT: Duration = Duration.ofSeconds(20)
        const val DEFAULT_VAT = 15
    }
}
