package org.stuvvion.stuvcommerce.invoicing.application.service

import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import org.stuvvion.stuvcommerce.invoicing.domain.model.sriPaymentMethod
import org.stuvvion.stuvcommerce.invoicing.api.BuyerTaxData
import org.stuvvion.stuvcommerce.invoicing.api.InvoiceOffer
import org.stuvvion.stuvcommerce.invoicing.api.InvoicingApi
import org.stuvvion.stuvcommerce.invoicing.api.PaidOrder
import org.stuvvion.stuvcommerce.invoicing.api.TaxIdType
import org.stuvvion.stuvcommerce.invoicing.domain.model.CreditStatus
import org.stuvvion.stuvcommerce.invoicing.domain.model.SupportDocument
import org.stuvvion.stuvcommerce.invoicing.application.port.input.EmissionPointOption
import org.stuvvion.stuvcommerce.invoicing.application.port.input.ManageInvoicing
import org.stuvvion.stuvcommerce.invoicing.application.port.output.Emission
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoiceIssuer
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoicingRefused
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoicingRepository
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoicingUnavailable
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceBuyer
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceDocument
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceLines
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceRequest
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceStatus
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoicingSettings
import org.stuvvion.stuvcommerce.invoicing.domain.model.VAT_RATES
import org.stuvvion.stuvcommerce.invoicing.domain.model.retryDelay
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

/**
 * Factura electrónica de cada pedido pagado. Se anota en la transacción que confirma el pedido y un planificador la envía;
 * un fallo de facturación nunca afecta a la venta. El SRI la firma, la autoriza y Facturación la envía por correo al comprador.
 */
class InvoicingService(private val repo: InvoicingRepository, private val issuer: InvoiceIssuer, private val clock: Clock) : InvoicingApi, ManageInvoicing {
    private val log = LoggerFactory.getLogger(javaClass)
    override val available: Boolean get() = issuer.configured

    private suspend fun active(org: UUID, currency: String): InvoicingSettings? =
        if (!issuer.configured || currency != "USD") null else repo.settings(org)?.takeIf { it.enabled && it.emissionPointId != null }

    override suspend fun offer(organizationId: UUID, currency: String, totalCents: Long): InvoiceOffer {
        val on = active(organizationId, currency) != null
        return InvoiceOffer(on, on && totalCents > CONSUMER_FINAL_LIMIT_CENTS)
    }

    override suspend fun checkout(organizationId: UUID, ref: UUID, currency: String, totalCents: Long, buyer: BuyerTaxData?) {
        val offer = offer(organizationId, currency, totalCents)
        if (!offer.offered) return
        if (buyer == null) {
            if (offer.dataRequired) throw InvalidInputException("billing_required: sales over USD 50 need the buyer's identification for the invoice")
            return
        }
        repo.saveBuyer(organizationId, ref, check(buyer), now())
    }

    private fun check(b: BuyerTaxData): BuyerTaxData {
        val id = b.idNumber.trim().uppercase()
        val valid = when (b.idType) {
            TaxIdType.RUC -> id.matches(Regex("[0-9]{13}"))
            TaxIdType.CEDULA -> id.matches(Regex("[0-9]{10}"))
            else -> id.matches(Regex("[A-Z0-9-]{3,20}"))
        }
        if (!valid) throw InvalidInputException("billing.idNumber is not valid for ${b.idType}")
        val name = b.name.trim()
        if (name.isEmpty() || name.length > 300) throw InvalidInputException("billing.name is required")
        val address = b.address?.trim()?.ifEmpty { null }
        if (address != null && address.length > 300) throw InvalidInputException("billing.address is too long")
        return BuyerTaxData(b.idType, id, name, address)
    }

    override suspend fun orderPaid(organizationId: UUID, order: PaidOrder) {
        val buyer = repo.takeBuyer(organizationId, order.ref)
        val settings = active(organizationId, order.currency) ?: return
        if (order.totalCents <= 0) return
        val to = if (buyer == null) InvoiceBuyer(CONSUMER_FINAL, "9999999999999", "CONSUMIDOR FINAL", null, order.email)
        else InvoiceBuyer(buyer.idType.sriCode, buyer.idNumber, buyer.name, buyer.address, order.email)
        val request = InvoiceRequest(LocalDate.now(clock.withZone(ECUADOR)), to, InvoiceLines.of(order, settings.vatPercent), settings.vatPercent, order.totalCents, sriPaymentMethod(order.tender))
        repo.enqueue(organizationId, order.orderId, request, now())
    }

    override suspend fun orderRefunded(organizationId: UUID, orderId: UUID) = repo.refunded(organizationId, orderId, now())

    /** Envía o consulta las que tocan. Devuelve cuántas quedaron autorizadas. */
    suspend fun processDue(limit: Int): Int {
        if (!issuer.configured) return 0
        repo.purgeBuyers(now().minus(Duration.ofDays(30)))
        repo.purgeRequests(now().minus(CREDIT_NOTE_WINDOW))
        val invoices = repo.claimDue(limit, now(), LEASE).count { process(it) }
        return invoices + repo.claimDueCreditNotes(limit, now(), LEASE).count { processCredit(it) }
    }

    private suspend fun process(d: InvoiceDocument): Boolean {
        try {
            val result = if (d.externalId != null) issuer.status(d.organizationId, d.externalId) else {
                val point = repo.settings(d.organizationId)?.emissionPointId ?: return retry(d, "no_emission_point")
                issuer.emit(d.organizationId, point, "sc-${d.orderId}-${d.round}", d.request ?: return reject(d, "no_data"))
            }
            when (result.outcome) {
                Emission.Outcome.AUTHORIZED -> {
                    if (d.externalId == null) repo.sent(d.orderId, result.externalId, result.accessKey, now())
                    repo.close(d.orderId, InvoiceStatus.AUTHORIZED, null, now())
                    return true
                }
                Emission.Outcome.REJECTED -> {
                    if (d.externalId == null) repo.sent(d.orderId, result.externalId, result.accessKey, now())
                    return reject(d, result.error ?: "rejected_by_tax_authority")
                }
                Emission.Outcome.IN_PROGRESS -> {
                    val at = now() + (retryDelay(d.attempts + 1) ?: Duration.ofHours(12))
                    if (d.externalId == null) repo.sent(d.orderId, result.externalId, result.accessKey, at) else repo.retryAt(d.orderId, result.error, at)
                    return false
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: InvoicingRefused) {
            // Ya enviada: un rechazo al consultar (plan vencido, permiso) no la anula; se sigue consultando.
            return if (d.externalId == null) reject(d, e.reason) else retry(d, e.reason)
        } catch (e: InvoicingUnavailable) {
            return retry(d, e.reason)
        } catch (e: Exception) {
            // Una factura con problemas no detiene a las demás.
            return retry(d, "internal: ${e.javaClass.simpleName}")
        }
    }

    /** Nota de crédito por el total, cuando el pedido reembolsado ya tiene factura autorizada. */
    private suspend fun processCredit(d: InvoiceDocument): Boolean {
        try {
            val result = if (d.credit.externalId != null) issuer.status(d.organizationId, d.credit.externalId) else {
                val request = d.request ?: return manual(d, "no_data")
                // El SRI no admite notas de crédito sobre facturas a consumidor final.
                if (request.buyer.idType == CONSUMER_FINAL) return manual(d, "consumer_final")
                val support = SupportDocument.fromAccessKey(d.accessKey) ?: return manual(d, "no_access_key")
                val point = repo.settings(d.organizationId)?.emissionPointId ?: return retryCredit(d, "no_emission_point")
                issuer.creditNote(d.organizationId, point, "sc-cn-${d.orderId}-${d.credit.round}", LocalDate.ofInstant(clock.instant(), ECUADOR), support, request)
            }
            val unsent = d.credit.externalId == null
            when (result.outcome) {
                Emission.Outcome.AUTHORIZED -> {
                    if (unsent) repo.creditSent(d.orderId, result.externalId, result.accessKey, now())
                    repo.creditClose(d.orderId, CreditStatus.AUTHORIZED, null, now())
                    return true
                }
                Emission.Outcome.REJECTED -> {
                    if (unsent) repo.creditSent(d.orderId, result.externalId, result.accessKey, now())
                    return rejectCredit(d, result.error ?: "rejected_by_tax_authority")
                }
                Emission.Outcome.IN_PROGRESS -> {
                    val at = now() + (retryDelay(d.credit.attempts + 1) ?: Duration.ofHours(12))
                    if (unsent) repo.creditSent(d.orderId, result.externalId, result.accessKey, at) else repo.creditRetryAt(d.orderId, result.error, at)
                    return false
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: InvoicingRefused) {
            return if (d.credit.externalId == null) rejectCredit(d, e.reason) else retryCredit(d, e.reason)
        } catch (e: InvoicingUnavailable) {
            return retryCredit(d, e.reason)
        } catch (e: Exception) {
            return retryCredit(d, "internal: ${e.javaClass.simpleName}")
        }
    }

    private suspend fun retryCredit(d: InvoiceDocument, error: String): Boolean {
        val delay = retryDelay(d.credit.attempts + 1) ?: if (d.credit.externalId == null) return rejectCredit(d, error) else Duration.ofHours(12)
        repo.creditRetryAt(d.orderId, error.take(500), now() + delay)
        return false
    }

    private suspend fun rejectCredit(d: InvoiceDocument, error: String): Boolean {
        log.warn("credit note not issued org={} order={}", d.organizationId, d.orderId)
        repo.creditClose(d.orderId, CreditStatus.REJECTED, error.take(500), now())
        return false
    }

    private suspend fun manual(d: InvoiceDocument, reason: String): Boolean {
        repo.creditClose(d.orderId, CreditStatus.MANUAL, reason, now())
        return false
    }

    private suspend fun retry(d: InvoiceDocument, error: String): Boolean {
        // Una factura ya enviada nunca se da por perdida aquí: reintentarla como nueva podría duplicarla.
        val delay = retryDelay(d.attempts + 1) ?: if (d.externalId == null) return reject(d, error) else Duration.ofHours(12)
        repo.retryAt(d.orderId, error.take(500), now() + delay)
        return false
    }

    private suspend fun reject(d: InvoiceDocument, error: String): Boolean {
        log.warn("invoice not issued org={} order={}", d.organizationId, d.orderId)
        repo.close(d.orderId, InvoiceStatus.REJECTED, error.take(500), now())
        return false
    }

    override suspend fun settings(organizationId: UUID): InvoicingSettings = repo.settings(organizationId) ?: InvoicingSettings()

    override suspend fun save(organizationId: UUID, settings: InvoicingSettings): InvoicingSettings {
        if (settings.vatPercent !in VAT_RATES) throw InvalidInputException("vatPercent must be 0, 5 or 15")
        if (settings.enabled) {
            if (!issuer.configured) throw ConflictException("invoicing_unavailable: this server is not connected to electronic invoicing")
            val point = settings.emissionPointId ?: throw InvalidInputException("emissionPointId is required")
            if (emissionPoints(organizationId).none { it.id == point }) throw InvalidInputException("emissionPointId does not belong to the organization")
        }
        repo.saveSettings(organizationId, settings, now())
        return settings
    }

    override suspend fun emissionPoints(organizationId: UUID): List<EmissionPointOption> {
        if (!issuer.configured) return emptyList()
        return try {
            issuer.emissionPoints(organizationId)
        } catch (e: InvoicingUnavailable) {
            throw ConflictException("invoicing_unreachable: try again in a few minutes")
        } catch (e: InvoicingRefused) {
            throw ConflictException("invoicing_refused: ${e.reason}")
        }
    }

    override suspend fun document(organizationId: UUID, orderId: UUID): InvoiceDocument = repo.find(organizationId, orderId) ?: throw NotFoundException("invoice not found")

    override suspend fun retry(organizationId: UUID, orderId: UUID): InvoiceDocument {
        document(organizationId, orderId)
        if (!repo.reopen(organizationId, orderId, now()) && !repo.reopenCredit(organizationId, orderId, now())) throw ConflictException("only a rejected invoice or credit note can be retried")
        return document(organizationId, orderId)
    }

    private fun now() = clock.instant().truncatedTo(ChronoUnit.MICROS)

    private companion object {
        /** Límite del SRI para facturar a consumidor final. */
        const val CONSUMER_FINAL_LIMIT_CENTS = 5_000L
        const val CONSUMER_FINAL = "07"
        /** Plazo durante el que se guardan los datos del comprador para poder emitir la nota de crédito. */
        val CREDIT_NOTE_WINDOW: Duration = Duration.ofDays(365)
        val ECUADOR: ZoneId = ZoneId.of("America/Guayaquil")
        val LEASE: Duration = Duration.ofMinutes(5)
    }
}
