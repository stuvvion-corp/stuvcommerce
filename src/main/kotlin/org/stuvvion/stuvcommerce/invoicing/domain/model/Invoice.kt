package org.stuvvion.stuvcommerce.invoicing.domain.model

import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** [vatPercent] es el IVA incluido en los precios de la tienda (0, 5 o 15). */
data class InvoicingSettings(val enabled: Boolean = false, val emissionPointId: UUID? = null, val vatPercent: Int = 15)

val VAT_RATES = mapOf(0 to "ZERO", 5 to "FIVE", 15 to "FIFTEEN")

enum class InvoiceStatus { PENDING, SENT, AUTHORIZED, REJECTED, CANCELLED }

data class InvoiceBuyer(val idType: String, val idNumber: String, val name: String, val address: String?, val email: String)

data class InvoiceLine(val code: String, val description: String, val quantity: Int, val unitPrice: BigDecimal, val discount: BigDecimal)

/** Lo que se envía a facturación, salvo el punto de emisión (se toma el vigente al enviar). */
data class InvoiceRequest(val issueDate: LocalDate, val buyer: InvoiceBuyer, val lines: List<InvoiceLine>, val vatPercent: Int, val totalCents: Long)

data class InvoiceDocument(
    val orderId: UUID, val organizationId: UUID, val status: InvoiceStatus, val request: InvoiceRequest?,
    val externalId: UUID?, val accessKey: String?, val error: String?, val creditNoteNeeded: Boolean, val attempts: Int, val createdAt: Instant, val round: Int = 0,
)

/** null: se desiste y lo decide el comercio. */
fun retryDelay(attempt: Int): Duration? = when {
    attempt <= 1 -> Duration.ofSeconds(30)
    attempt == 2 -> Duration.ofMinutes(2)
    attempt <= 5 -> Duration.ofMinutes(15)
    attempt <= 30 -> Duration.ofHours(2)
    else -> null
}
