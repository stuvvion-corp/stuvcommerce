package org.stuvvion.stuvcommerce.invoicing.domain.model

import org.stuvvion.stuvcommerce.shared.domain.Tender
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

data class InvoiceLine(val code: String, val description: String, val quantity: Int, val unitPrice: BigDecimal, val discount: BigDecimal, /** null = la tarifa general de la solicitud. */ val vatPercent: Int? = null)

/** Lo que se envía a facturación, salvo el punto de emisión (se toma el vigente al enviar). */
data class InvoiceRequest(val issueDate: LocalDate, val buyer: InvoiceBuyer, val lines: List<InvoiceLine>, val vatPercent: Int, val totalCents: Long, val paymentMethod: String = CARD_PAYMENT)

/** Forma de pago de la tabla del SRI según cómo se cobró: 01 efectivo, 19 tarjeta de crédito, 20 otros con el sistema financiero. */
fun sriPaymentMethod(tender: Tender?): String = when (tender) {
    Tender.CASH -> "01"
    Tender.TRANSFER, Tender.ACCOUNT -> "20"
    // Datáfono o pasarela en línea.
    Tender.CARD_TERMINAL, null -> CARD_PAYMENT
}

private const val CARD_PAYMENT = "19"

/** Estado de la nota de crédito; null: aún no enviada (o no hace falta). MANUAL: el comercio la resuelve en Facturación o en el portal del SRI. */
enum class CreditStatus { SENT, AUTHORIZED, REJECTED, MANUAL }

data class CreditNote(val status: CreditStatus? = null, val externalId: UUID? = null, val accessKey: String? = null, val error: String? = null, val attempts: Int = 0, val round: Int = 0)

/** La factura que la nota de crédito modifica: número 001-001-000000001 y fecha, ambos dentro de la clave de acceso del SRI (49 dígitos). */
data class SupportDocument(val number: String, val issueDate: LocalDate) {
    companion object {
        fun fromAccessKey(key: String?): SupportDocument? {
            if (key == null || key.length != 49 || !key.all { it.isDigit() }) return null
            val date = runCatching { LocalDate.of(key.substring(4, 8).toInt(), key.substring(2, 4).toInt(), key.substring(0, 2).toInt()) }.getOrNull() ?: return null
            return SupportDocument("${key.substring(24, 27)}-${key.substring(27, 30)}-${key.substring(30, 39)}", date)
        }
    }
}

data class InvoiceDocument(
    val orderId: UUID, val organizationId: UUID, val status: InvoiceStatus, val request: InvoiceRequest?,
    val externalId: UUID?, val accessKey: String?, val error: String?, val creditNoteNeeded: Boolean, val attempts: Int, val createdAt: Instant, val round: Int = 0, val credit: CreditNote = CreditNote(),
)

/** null: se desiste y lo decide el comercio. */
fun retryDelay(attempt: Int): Duration? = when {
    attempt <= 1 -> Duration.ofSeconds(30)
    attempt == 2 -> Duration.ofMinutes(2)
    attempt <= 5 -> Duration.ofMinutes(15)
    attempt <= 30 -> Duration.ofHours(2)
    else -> null
}
