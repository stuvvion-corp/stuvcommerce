package org.stuvvion.stuvcommerce.invoicing.application.port.output

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import org.stuvvion.stuvcommerce.invoicing.api.BuyerTaxData
import org.stuvvion.stuvcommerce.invoicing.application.port.input.EmissionPointOption
import org.stuvvion.stuvcommerce.invoicing.domain.model.CreditStatus
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceDocument
import org.stuvvion.stuvcommerce.invoicing.domain.model.SupportDocument
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceRequest
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceStatus
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoicingSettings

interface InvoicingRepository {
    suspend fun settings(organizationId: UUID): InvoicingSettings?
    suspend fun saveSettings(organizationId: UUID, settings: InvoicingSettings, now: Instant)

    suspend fun saveBuyer(organizationId: UUID, ref: UUID, buyer: BuyerTaxData, now: Instant)
    /** Lo devuelve y lo borra. */
    suspend fun takeBuyer(organizationId: UUID, ref: UUID): BuyerTaxData?
    suspend fun purgeBuyers(before: Instant)

    suspend fun enqueue(organizationId: UUID, orderId: UUID, request: InvoiceRequest, now: Instant)
    suspend fun find(organizationId: UUID, orderId: UUID): InvoiceDocument?
    suspend fun claimDue(limit: Int, now: Instant, lease: Duration): List<InvoiceDocument>
    suspend fun sent(orderId: UUID, externalId: UUID, accessKey: String?, nextAt: Instant)
    suspend fun retryAt(orderId: UUID, error: String?, at: Instant)
    /** AUTHORIZED y REJECTED conservan los datos: hacen falta para la nota de crédito o para reintentar. */
    suspend fun close(orderId: UUID, status: InvoiceStatus, error: String?, now: Instant)
    suspend fun reopen(organizationId: UUID, orderId: UUID, now: Instant): Boolean
    suspend fun refunded(organizationId: UUID, orderId: UUID, now: Instant)

    /** Facturas autorizadas de pedidos reembolsados cuya nota de crédito falta. */
    suspend fun claimDueCreditNotes(limit: Int, now: Instant, lease: Duration): List<InvoiceDocument>
    suspend fun creditSent(orderId: UUID, externalId: UUID, accessKey: String?, nextAt: Instant)
    suspend fun creditRetryAt(orderId: UUID, error: String?, at: Instant)
    /** AUTHORIZED borra los datos del comprador. */
    suspend fun creditClose(orderId: UUID, status: CreditStatus, error: String?, now: Instant)
    suspend fun reopenCredit(organizationId: UUID, orderId: UUID, now: Instant): Boolean
    /** Borra los datos del comprador de las facturas autorizadas hace más de este tiempo. */
    suspend fun purgeRequests(before: Instant)
}

data class Emission(val externalId: UUID, val accessKey: String?, val outcome: Outcome, val error: String?) {
    enum class Outcome { AUTHORIZED, REJECTED, IN_PROGRESS }
}

/** Facturación no contestó o falló: se reintenta. */
class InvoicingUnavailable(val reason: String) : RuntimeException(reason)
/** Facturación rechazó la petición: repetirla igual no sirve. */
class InvoicingRefused(val reason: String) : RuntimeException(reason)

/** Servicio de facturación electrónica, actuando en nombre del comercio. */
interface InvoiceIssuer {
    val configured: Boolean
    suspend fun emit(organizationId: UUID, emissionPointId: UUID, idempotencyKey: String, request: InvoiceRequest): Emission
    suspend fun status(organizationId: UUID, externalId: UUID): Emission
    /** Nota de crédito por el total de la factura [support]. */
    suspend fun creditNote(organizationId: UUID, emissionPointId: UUID, idempotencyKey: String, issueDate: LocalDate, support: SupportDocument, request: InvoiceRequest): Emission
    suspend fun emissionPoints(organizationId: UUID): List<EmissionPointOption>
}

/** El servidor no está conectado con Facturación: no se ofrece ni se emite nada. */
object DisabledInvoiceIssuer : InvoiceIssuer {
    override val configured = false
    override suspend fun emit(organizationId: UUID, emissionPointId: UUID, idempotencyKey: String, request: InvoiceRequest): Emission = throw InvoicingUnavailable("invoicing_disabled")
    override suspend fun status(organizationId: UUID, externalId: UUID): Emission = throw InvoicingUnavailable("invoicing_disabled")
    override suspend fun creditNote(organizationId: UUID, emissionPointId: UUID, idempotencyKey: String, issueDate: LocalDate, support: SupportDocument, request: InvoiceRequest): Emission =
        throw InvoicingUnavailable("invoicing_disabled")
    override suspend fun emissionPoints(organizationId: UUID): List<EmissionPointOption> = emptyList()
}
