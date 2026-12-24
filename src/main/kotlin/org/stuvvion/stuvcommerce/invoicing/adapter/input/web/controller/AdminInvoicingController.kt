package org.stuvvion.stuvcommerce.invoicing.adapter.input.web.controller

import java.util.UUID
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.stuvvion.stuvcommerce.invoicing.application.port.input.EmissionPointOption
import org.stuvvion.stuvcommerce.invoicing.application.port.input.ManageInvoicing
import org.stuvvion.stuvcommerce.invoicing.domain.model.CreditStatus
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceDocument
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoicingSettings
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner

data class InvoicingSettingsRequest(val enabled: Boolean, val emissionPointId: UUID? = null, val vatPercent: Int = 15)
data class InvoicingSettingsResponse(val available: Boolean, val enabled: Boolean, val emissionPointId: UUID?, val vatPercent: Int)
/** `status`: PENDING, SENT (esperando al SRI), AUTHORIZED, REJECTED o CANCELLED. `creditNoteNeeded`: se reembolsó y falta la nota de crédito.
 *  `creditNoteStatus`: SENT, AUTHORIZED, REJECTED o MANUAL (la resuelve el comercio); null si aún no se envió o no hace falta. */
data class OrderInvoiceResponse(
    val status: String, val accessKey: String?, val error: String?, val creditNoteNeeded: Boolean,
    val creditNoteStatus: String? = null, val creditNoteAccessKey: String? = null, val creditNoteError: String? = null,
)

private fun InvoiceDocument.toResponse() = OrderInvoiceResponse(
    status.name, accessKey, error, creditNoteNeeded && credit.status != CreditStatus.AUTHORIZED, credit.status?.name, credit.accessKey, credit.error,
)

/** Factura electrónica de los pedidos: ajustes del comercio y estado de cada factura. */
@RestController
@RequestMapping("/api/v1/admin/invoicing")
class AdminInvoicingController(private val invoicing: ManageInvoicing) {
    @GetMapping
    suspend fun get(auth: Authentication): InvoicingSettingsResponse = response(invoicing.settings(auth.organizationId()))

    @PutMapping
    suspend fun save(auth: Authentication, @RequestBody body: InvoicingSettingsRequest): InvoicingSettingsResponse {
        auth.requireOwner()
        return response(invoicing.save(auth.organizationId(), InvoicingSettings(body.enabled, body.emissionPointId, body.vatPercent)))
    }

    @GetMapping("/emission-points")
    suspend fun emissionPoints(auth: Authentication): List<EmissionPointOption> {
        auth.requireOwner()
        return invoicing.emissionPoints(auth.organizationId())
    }

    @GetMapping("/orders/{orderId}")
    suspend fun order(auth: Authentication, @PathVariable orderId: UUID): OrderInvoiceResponse = invoicing.document(auth.organizationId(), orderId).toResponse()

    @PostMapping("/orders/{orderId}/retry")
    suspend fun retry(auth: Authentication, @PathVariable orderId: UUID): OrderInvoiceResponse {
        auth.requireOwner()
        return invoicing.retry(auth.organizationId(), orderId).toResponse()
    }

    private fun response(s: InvoicingSettings) = InvoicingSettingsResponse(invoicing.available, s.enabled, s.emissionPointId, s.vatPercent)
}
