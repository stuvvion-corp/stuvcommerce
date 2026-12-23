package org.stuvvion.stuvcommerce.invoicing.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceDocument
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoicingSettings

data class EmissionPointOption(val id: UUID, val label: String)

interface ManageInvoicing {
    /** false: el servidor no está conectado con Facturación. */
    val available: Boolean
    suspend fun settings(organizationId: UUID): InvoicingSettings
    suspend fun save(organizationId: UUID, settings: InvoicingSettings): InvoicingSettings
    suspend fun emissionPoints(organizationId: UUID): List<EmissionPointOption>
    suspend fun document(organizationId: UUID, orderId: UUID): InvoiceDocument
    suspend fun retry(organizationId: UUID, orderId: UUID): InvoiceDocument
}
