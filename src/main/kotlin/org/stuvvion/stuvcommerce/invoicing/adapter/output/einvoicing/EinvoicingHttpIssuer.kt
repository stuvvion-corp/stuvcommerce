package org.stuvvion.stuvcommerce.invoicing.adapter.output.einvoicing

import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.reactive.awaitSingle
import kotlinx.coroutines.time.withTimeout
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.WebClient
import org.stuvvion.stuvcommerce.invoicing.application.port.input.EmissionPointOption
import org.stuvvion.stuvcommerce.invoicing.application.port.output.Emission
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoiceIssuer
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoicingRefused
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoicingUnavailable
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceRequest
import org.stuvvion.stuvcommerce.invoicing.domain.model.SupportDocument
import org.stuvvion.stuvcommerce.invoicing.domain.model.VAT_RATES
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/** Token corto de Management para actuar en Facturación en nombre de una organización. */
fun interface OrganizationTokenSource {
    suspend fun tokenFor(organizationId: UUID): String
}

/** Cliente de `einvoicing` (`/api/v1/invoices`). La organización emisora va en el token. Nunca registra cuerpos: llevan datos fiscales. */
class EinvoicingHttpIssuer(private val http: WebClient, private val tokens: OrganizationTokenSource, private val json: ObjectMapper) : InvoiceIssuer {
    override val configured = true

    override suspend fun emit(organizationId: UUID, emissionPointId: UUID, idempotencyKey: String, request: InvoiceRequest): Emission {
        val total = BigDecimal.valueOf(request.totalCents, 2)
        val body = mapOf(
            "emissionPointId" to emissionPointId.toString(),
            "issueDate" to request.issueDate.toString(),
            "buyer" to buyer(request),
            "lines" to lines(request),
            // 19: tarjeta de crédito (tabla de formas de pago del SRI).
            "payments" to listOf(mapOf("method" to "19", "total" to total)),
        )
        return post(organizationId, "/api/v1/invoices", idempotencyKey, body)
    }

    override suspend fun creditNote(organizationId: UUID, emissionPointId: UUID, idempotencyKey: String, issueDate: LocalDate, support: SupportDocument, request: InvoiceRequest): Emission =
        // Los comprobantes derivados reciben los datos dentro de `data`.
        post(organizationId, "/api/v1/credit-notes", idempotencyKey, mapOf(
            "emissionPointId" to emissionPointId.toString(),
            "data" to mapOf(
                "issueDate" to issueDate.toString(), "buyer" to buyer(request), "lines" to lines(request), "reason" to "Reembolso del pedido",
                "support" to mapOf("docCode" to "01", "number" to support.number, "issueDate" to support.issueDate.toString()),
            ),
        ))

    private fun buyer(request: InvoiceRequest) = with(request.buyer) { mapOf("idType" to idType, "id" to idNumber, "name" to name, "address" to address, "email" to email) }

    private fun lines(request: InvoiceRequest) = request.lines.map {
        mapOf("mainCode" to it.code, "description" to it.description, "quantity" to it.quantity, "unitPrice" to it.unitPrice, "discount" to it.discount, "vat" to VAT_RATES.getValue(it.vatPercent ?: request.vatPercent))
    }

    private suspend fun post(organizationId: UUID, path: String, idempotencyKey: String, body: Any): Emission {
        val token = tokens.tokenFor(organizationId)
        return emission(call { http.post().uri(path).headers { it.setBearerAuth(token); it.set("Idempotency-Key", idempotencyKey) }.contentType(MediaType.APPLICATION_JSON).bodyValue(body) })
    }

    override suspend fun status(organizationId: UUID, externalId: UUID): Emission = emission(get(organizationId, "/api/v1/invoices/{id}", externalId))

    override suspend fun emissionPoints(organizationId: UUID): List<EmissionPointOption> =
        get(organizationId, "/api/v1/issuers").toList().flatMap { issuer ->
            val name = issuer.text("tradeName") ?: issuer.text("legalName") ?: issuer.text("ruc").orEmpty()
            // 1: pruebas del SRI; 2: producción.
            val test = if (issuer.path("environment").asInt(0) == 1) " (pruebas)" else ""
            val id = issuer.text("id") ?: return@flatMap emptyList<EmissionPointOption>()
            get(organizationId, "/api/v1/issuers/{id}/emission-points", id).toList().filter { it.path("active").asBoolean(false) }.map { p ->
                EmissionPointOption(UUID.fromString(p.text("id")), "$name · ${p.text("est").orEmpty()}-${p.text("code").orEmpty()}$test")
            }
        }

    private suspend fun get(organizationId: UUID, path: String, vararg vars: Any): JsonNode {
        val token = tokens.tokenFor(organizationId)
        return call { http.get().uri(path, *vars).headers { it.setBearerAuth(token) } }
    }

    private class Reply(val status: Int, val body: ByteArray)

    private suspend fun call(request: () -> WebClient.RequestHeadersSpec<*>): JsonNode {
        val reply = try {
            withTimeout(TIMEOUT) {
                request().exchangeToMono { r -> r.bodyToMono(ByteArray::class.java).defaultIfEmpty(ByteArray(0)).map { Reply(r.statusCode().value(), it) } }.awaitSingle()
            }
        } catch (e: TimeoutCancellationException) {
            throw InvoicingUnavailable("einvoicing_timeout")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw InvoicingUnavailable("einvoicing_unreachable")
        }
        val body = runCatching { json.readTree(reply.body) }.getOrNull()
        if (reply.status in 200..299) return body ?: throw InvoicingUnavailable("einvoicing_bad_response")
        if (reply.status !in 400..499 || reply.status == 401 || reply.status == 408 || reply.status == 429) throw InvoicingUnavailable("einvoicing_http_${reply.status}")
        val detail = body?.text("detail") ?: body?.text("message")
        throw InvoicingRefused("einvoicing_http_${reply.status}" + (detail?.let { ": $it" } ?: ""))
    }

    private fun emission(o: JsonNode): Emission {
        val id = o.text("id")?.let { runCatching { UUID.fromString(it) }.getOrNull() } ?: throw InvoicingUnavailable("einvoicing_bad_response")
        val outcome = when (o.text("state")) {
            "AUTHORIZED" -> Emission.Outcome.AUTHORIZED
            "NOT_AUTHORIZED", "RETURNED", "FAILED", "VALIDATION_FAILED" -> Emission.Outcome.REJECTED
            else -> Emission.Outcome.IN_PROGRESS
        }
        return Emission(id, o.text("accessKey"), outcome, o.text("lastError"))
    }

    private fun JsonNode.text(field: String): String? = path(field).takeIf { it.isString }?.asString()?.takeIf { it.isNotBlank() }

    private companion object { val TIMEOUT: Duration = Duration.ofSeconds(20) }
}
