package org.stuvvion.stuvcommerce.payments.adapter.output.nuvei

import org.stuvvion.stuvcommerce.shared.domain.TaxedAmount
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.ConnectException
import java.net.UnknownHostException
import java.time.Clock
import java.time.Duration
import java.util.UUID
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.reactor.awaitSingle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientRequestException
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayCharge
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayRefundOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.NuveiAccountRepository
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.SecretCipher
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerification
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerifier
import org.stuvvion.stuvcommerce.payments.application.service.NuveiAccountService
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction.State
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiAccount
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiEnvironment

/**
 * Nuvei Ecuador (Paymentez), API de tarjetas, con la cuenta de CADA comercio. La tarjeta se tokeniza en el navegador con el SDK de Paymentez usando
 * el correo del comprador como `user.id`; aquí solo llega el token. Nunca se registran cuerpos ni cabeceras.
 * Contrato: https://developers.paymentez.com/api/ (Debit with token, Refund, Transaction info, Webhook).
 */
class NuveiPaymentGateway(
    private val web: WebClient,
    private val accounts: NuveiAccountRepository,
    private val cipher: SecretCipher,
    private val baseUrls: Map<NuveiEnvironment, String>,
    private val clock: Clock,
    private val timeout: Duration = Duration.ofSeconds(20),
) : PaymentGateway, WebhookVerifier {

    override suspend fun ready(organizationId: UUID): Boolean = accounts.find(organizationId)?.enabled == true

    override suspend fun capture(charge: GatewayCharge): GatewayOutcome {
        val account = accounts.find(charge.organizationId)?.takeIf { it.enabled } ?: return GatewayOutcome.Declined("payments_not_configured")
        if (charge.currency != CURRENCY) return GatewayOutcome.Declined("currency_not_supported")
        val reply = try {
            send(account, "/v2/transaction/debit/", debitBody(charge, account.vatPercent))
        } catch (e: WebClientRequestException) {
            // Solo es seguro reenviar si ni siquiera hubo conexión. Cualquier otro corte pudo ocurrir con el cobro ya hecho.
            return if (e.cause.let { it is ConnectException || it is UnknownHostException }) GatewayOutcome.NotProcessed("nuvei_unreachable") else GatewayOutcome.Unknown("nuvei_connection_lost")
        } catch (_: TimeoutException) {
            return GatewayOutcome.Unknown("nuvei_timeout")
        }
        val t = reply.json["transaction"] as? JsonObject
        return when {
            t != null -> outcome(charge, t)
            reply.status == 401 -> GatewayOutcome.Declined("nuvei_credentials_rejected")
            reply.status == 429 -> GatewayOutcome.NotProcessed("nuvei_rate_limited")
            reply.status in 400..499 -> GatewayOutcome.Declined("card_rejected")
            else -> GatewayOutcome.Unknown("nuvei_http_${reply.status}")
        }
    }

    private fun outcome(charge: GatewayCharge, json: JsonObject): GatewayOutcome {
        val id = json.str("id")
        val t = id?.let { transaction(it, json) }
        return when {
            t == null -> if (json.str("status") == "failure") GatewayOutcome.Declined(json.reason()) else GatewayOutcome.Unknown("nuvei_no_transaction_id")
            // Aprobado = success + 3, y además por el importe pedido. Si no cuadra, se queda sin confirmar y lo mira una persona.
            t.state == State.CAPTURED -> if (t.amountCents == charge.amountCents) GatewayOutcome.Captured(id) else GatewayOutcome.Unknown("amount_mismatch", id)
            t.state == State.DECLINED || t.state == State.REFUNDED -> GatewayOutcome.Declined(t.detail ?: "declined", id)
            // El reto 3DS interactivo no está soportado: sin completar, el banco nunca autoriza el cobro.
            json.str("status_detail") in CHALLENGE -> GatewayOutcome.Declined("3ds_challenge_required", id)
            else -> GatewayOutcome.Unknown("pending", id)
        }
    }

    override suspend fun transaction(organizationId: UUID, gatewayRef: String): GatewayTransaction? {
        val account = accounts.find(organizationId) ?: return null
        if (!SAFE_ID.matches(gatewayRef)) return null
        val reply = try { fetch(account, "/v2/transaction/$gatewayRef/") } catch (_: WebClientRequestException) { return null } catch (_: TimeoutException) { return null }
        val json = reply.takeIf { it.status in 200..299 }?.json?.get("transaction") as? JsonObject ?: return null
        return transaction(gatewayRef, json)
    }

    /** Sin clave de idempotencia: se consulta antes de pedir el reembolso y, si la respuesta no es concluyente, también después. */
    override suspend fun refund(organizationId: UUID, gatewayRef: String): GatewayRefundOutcome {
        val account = accounts.find(organizationId) ?: return GatewayRefundOutcome.Unavailable("payments_not_configured")
        when (transaction(organizationId, gatewayRef)?.state) {
            State.REFUNDED -> return GatewayRefundOutcome.Refunded
            State.CAPTURED -> Unit
            else -> return GatewayRefundOutcome.Unavailable("not_refundable_now")
        }
        val reply = try {
            send(account, "/v2/transaction/refund/", buildJsonObject { putJsonObject("transaction") { put("id", gatewayRef) } })
        } catch (_: WebClientRequestException) { null } catch (_: TimeoutException) { null }
        if (reply != null && reply.status in 200..299 && reply.json.str("status") == "success") return GatewayRefundOutcome.Refunded
        return if (transaction(organizationId, gatewayRef)?.state == State.REFUNDED) GatewayRefundOutcome.Refunded else GatewayRefundOutcome.Unavailable("refund_not_confirmed")
    }

    override suspend fun verify(organizationId: UUID, body: String): WebhookVerification {
        val account = accounts.find(organizationId) ?: return WebhookVerification.Rejected
        val root = parse(body)
        val t = root["transaction"] as? JsonObject ?: return WebhookVerification.Rejected
        val id = t.str("id")?.takeIf(SAFE_ID::matches) ?: return WebhookVerification.Rejected
        val stoken = t.str("stoken") ?: return WebhookVerification.Rejected
        val userId = (root["user"] as? JsonObject)?.str("id") ?: return WebhookVerification.Rejected
        if (t.str("application_code") != account.appCode) return WebhookVerification.Rejected
        return if (NuveiAuth.stokenMatches(stoken, id, account.appCode, userId, key(account))) WebhookVerification.Authentic(id) else WebhookVerification.Rejected
    }

    /** Los precios incluyen IVA: Paymentez exige el desglose y que cuadre con el total. */
    internal fun debitBody(c: GatewayCharge, vatPercent: BigDecimal): JsonObject {
        val total = BigDecimal.valueOf(c.amountCents, 2)
        // taxable_amount es solo lo gravado, sin IVA; lo que va al 0 % queda dentro de amount. Paymentez admite una tarifa: la de la parte gravada mayor.
        val byRate = c.taxed.ifEmpty { listOf(TaxedAmount(null, c.amountCents)) }
            .groupBy { it.vatPercent?.let(Int::toBigDecimal) ?: vatPercent }
            .mapValues { (_, parts) -> BigDecimal.valueOf(parts.sumOf { it.grossCents }, 2) }
            .filter { (rate, gross) -> rate.signum() > 0 && gross.signum() > 0 }
        val bases = byRate.mapValues { (rate, gross) -> gross.divide(BigDecimal.ONE + rate.movePointLeft(2), 2, RoundingMode.HALF_UP) }
        val taxable = bases.values.fold(BigDecimal.ZERO.setScale(2), BigDecimal::add)
        val vat = byRate.values.fold(BigDecimal.ZERO.setScale(2), BigDecimal::add) - taxable
        val percentage = byRate.maxByOrNull { it.value }?.key ?: BigDecimal.ZERO
        return buildJsonObject {
            putJsonObject("user") { put("id", c.customerEmail); put("email", c.customerEmail) }
            putJsonObject("order") {
                put("amount", total); put("description", "Pedido ${c.paymentId}"); put("dev_reference", c.paymentId.toString())
                put("vat", vat); put("taxable_amount", taxable); put("tax_percentage", percentage)
            }
            putJsonObject("card") { put("token", c.token) }
        }
    }

    private fun transaction(id: String, t: JsonObject): GatewayTransaction {
        val status = t.str("status")
        val detail = t.str("status_detail")?.toIntOrNull()
        val state = when {
            detail == 7 || detail == 29 -> State.REFUNDED
            status == "success" && detail == 3 -> State.CAPTURED
            status in setOf("failure", "cancelled", "canceled", "expired") -> State.DECLINED
            else -> State.PENDING
        }
        return GatewayTransaction(id, state, t.str("dev_reference"), t.str("amount")?.toBigDecimalOrNull()?.let(::cents), t.reason())
    }

    private data class Reply(val status: Int, val json: JsonObject)

    private suspend fun send(a: NuveiAccount, path: String, body: JsonObject): Reply =
        web.post().uri(url(a, path)).header("Auth-Token", token(a)).contentType(MediaType.APPLICATION_JSON).bodyValue(body.toString()).read()

    private suspend fun fetch(a: NuveiAccount, path: String): Reply = web.get().uri(url(a, path)).header("Auth-Token", token(a)).read()

    private suspend fun WebClient.RequestHeadersSpec<*>.read(): Reply =
        exchangeToMono { r -> r.bodyToMono(String::class.java).defaultIfEmpty("").map { Reply(r.statusCode().value(), parse(it)) } }.timeout(timeout).awaitSingle()

    private fun url(a: NuveiAccount, path: String) = java.net.URI.create(baseUrls.getValue(a.environment).trimEnd('/') + path)
    private fun token(a: NuveiAccount) = NuveiAuth.token(a.appCode, key(a), clock.instant().epochSecond)
    private fun key(a: NuveiAccount) = cipher.decrypt(a.appKeyCipher, NuveiAccountService.context(a.organizationId))
    private fun cents(v: BigDecimal): Long? = runCatching { v.movePointRight(2).longValueExact() }.getOrNull()
    private fun parse(body: String): JsonObject = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: JsonObject(emptyMap())
    private fun JsonObject.str(k: String): String? = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.reason(): String = (str("message") ?: str("current_status") ?: "declined").take(200)

    private companion object {
        const val CURRENCY = "USD" // única moneda de las cuentas de Nuvei Ecuador
        val CHALLENGE = setOf("35", "36")
        val SAFE_ID = Regex("^[A-Za-z0-9_-]{1,64}$")
    }
}
