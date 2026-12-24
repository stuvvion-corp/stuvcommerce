package org.stuvvion.stuvcommerce.invoicing.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.invoicing.api.BuyerTaxData
import org.stuvvion.stuvcommerce.invoicing.api.TaxIdType
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoicingRepository
import org.stuvvion.stuvcommerce.invoicing.domain.model.CreditNote
import org.stuvvion.stuvcommerce.invoicing.domain.model.CreditStatus
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceDocument
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceRequest
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceStatus
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoicingSettings
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc
import tools.jackson.databind.ObjectMapper

class R2dbcInvoicingRepository(private val db: DatabaseClient, private val json: ObjectMapper) : InvoicingRepository {

    override suspend fun settings(organizationId: UUID): InvoicingSettings? =
        db.sql("SELECT * FROM invoicing_settings WHERE org_id = :org").bind("org", organizationId).map { r, _ ->
            InvoicingSettings(r.get("enabled", Boolean::class.javaObjectType)!!, r.get("emission_point_id", UUID::class.java), r.get("vat_percent", Int::class.javaObjectType)!!)
        }.awaitOneOrNull()

    override suspend fun saveSettings(organizationId: UUID, settings: InvoicingSettings, now: Instant) {
        db.sql(
            "INSERT INTO invoicing_settings (org_id, enabled, emission_point_id, vat_percent, updated_at) VALUES (:org,:en,:p,:v,:at) " +
                "ON CONFLICT (org_id) DO UPDATE SET enabled = :en, emission_point_id = :p, vat_percent = :v, updated_at = :at",
        ).bind("org", organizationId).bind("en", settings.enabled).bindOrNull("p", settings.emissionPointId, UUID::class.java).bind("v", settings.vatPercent).bind("at", now.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun saveBuyer(organizationId: UUID, ref: UUID, buyer: BuyerTaxData, now: Instant) {
        db.sql("INSERT INTO invoicing_buyer (org_id, ref, id_type, id_number, name, address, created_at) VALUES (:org,:r,:t,:n,:nm,:a,:at) ON CONFLICT (org_id, ref) DO NOTHING")
            .bind("org", organizationId).bind("r", ref).bind("t", buyer.idType.name).bind("n", buyer.idNumber).bind("nm", buyer.name).bindOrNull("a", buyer.address, String::class.java).bind("at", now.utc())
            .fetch().awaitRowsUpdated()
    }

    override suspend fun takeBuyer(organizationId: UUID, ref: UUID): BuyerTaxData? =
        db.sql("DELETE FROM invoicing_buyer WHERE org_id = :org AND ref = :r RETURNING *").bind("org", organizationId).bind("r", ref).map { r, _ ->
            BuyerTaxData(TaxIdType.valueOf(r.get("id_type", String::class.java)!!), r.get("id_number", String::class.java)!!, r.get("name", String::class.java)!!, r.get("address", String::class.java))
        }.awaitOneOrNull()

    override suspend fun purgeBuyers(before: Instant) {
        db.sql("DELETE FROM invoicing_buyer WHERE created_at < :b").bind("b", before.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun enqueue(organizationId: UUID, orderId: UUID, request: InvoiceRequest, now: Instant) {
        db.sql(
            "INSERT INTO invoicing_document (order_id, org_id, status, request, next_attempt_at, created_at, updated_at) VALUES (:o,:org,'PENDING',:r,:at,:at,:at) ON CONFLICT (order_id) DO NOTHING",
        ).bind("o", orderId).bind("org", organizationId).bind("r", json.writeValueAsString(request)).bind("at", now.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun find(organizationId: UUID, orderId: UUID): InvoiceDocument? =
        db.sql("SELECT * FROM invoicing_document WHERE org_id = :org AND order_id = :o").bind("org", organizationId).bind("o", orderId).map { r, _ -> document(r) }.awaitOneOrNull()

    override suspend fun claimDue(limit: Int, now: Instant, lease: Duration): List<InvoiceDocument> =
        db.sql(
            "UPDATE invoicing_document SET next_attempt_at = :until WHERE order_id IN (SELECT order_id FROM invoicing_document WHERE status IN ('PENDING','SENT') AND next_attempt_at <= :now " +
                "ORDER BY next_attempt_at LIMIT :n FOR UPDATE SKIP LOCKED) RETURNING *",
        ).bind("until", (now + lease).utc()).bind("now", now.utc()).bind("n", limit).map { r, _ -> document(r) }.flow().toList()

    private fun document(r: Readable) = InvoiceDocument(
        r.get("order_id", UUID::class.java)!!, r.get("org_id", UUID::class.java)!!, InvoiceStatus.valueOf(r.get("status", String::class.java)!!),
        r.get("request", String::class.java)?.let { json.readValue(it, InvoiceRequest::class.java) },
        r.get("external_id", UUID::class.java), r.get("access_key", String::class.java), r.get("error", String::class.java),
        r.get("credit_note_needed", Boolean::class.javaObjectType)!!, r.get("attempts", Int::class.javaObjectType)!!, r.instant("created_at")!!, r.get("round", Int::class.javaObjectType)!!,
        CreditNote(
            r.get("credit_status", String::class.java)?.let(CreditStatus::valueOf), r.get("credit_external_id", UUID::class.java), r.get("credit_access_key", String::class.java),
            r.get("credit_error", String::class.java), r.get("credit_attempts", Int::class.javaObjectType)!!, r.get("credit_round", Int::class.javaObjectType)!!,
        ),
    )

    // Un reembolso mientras se enviaba la anuló aquí pero facturación la recibió: queda pendiente la nota de crédito.
    override suspend fun sent(orderId: UUID, externalId: UUID, accessKey: String?, nextAt: Instant) {
        db.sql("UPDATE invoicing_document SET status = 'SENT', credit_note_needed = credit_note_needed OR status = 'CANCELLED', external_id = :e, access_key = :k, error = NULL, attempts = 0, next_attempt_at = :at, updated_at = :at WHERE order_id = :o")
            .bind("e", externalId).bindOrNull("k", accessKey, String::class.java).bind("at", nextAt.utc()).bind("o", orderId).fetch().awaitRowsUpdated()
    }

    override suspend fun retryAt(orderId: UUID, error: String?, at: Instant) {
        db.sql("UPDATE invoicing_document SET attempts = attempts + 1, error = :e, next_attempt_at = :at WHERE order_id = :o")
            .bindOrNull("e", error, String::class.java).bind("at", at.utc()).bind("o", orderId).fetch().awaitRowsUpdated()
    }

    override suspend fun close(orderId: UUID, status: InvoiceStatus, error: String?, now: Instant) {
        // Rechazada y ya reembolsada: no hay factura que corregir ni que reintentar.
        val next = if (status == InvoiceStatus.REJECTED) "CASE WHEN credit_note_needed THEN 'CANCELLED' ELSE :st END" else ":st"
        val refunded = if (status == InvoiceStatus.REJECTED) ", credit_note_needed = false, request = CASE WHEN credit_note_needed THEN NULL ELSE request END" else ""
        db.sql("UPDATE invoicing_document SET status = $next, error = :e, updated_at = :at$refunded WHERE order_id = :o")
            .bind("st", status.name).bindOrNull("e", error, String::class.java).bind("at", now.utc()).bind("o", orderId).fetch().awaitRowsUpdated()
    }

    /** `external_id` en una rechazada: facturación la creó y el SRI la rechazó, así que la nueva emisión necesita otra clave. */
    override suspend fun reopen(organizationId: UUID, orderId: UUID, now: Instant): Boolean =
        db.sql(
            "UPDATE invoicing_document SET status = 'PENDING', round = round + CASE WHEN external_id IS NULL THEN 0 ELSE 1 END, external_id = NULL, access_key = NULL, error = NULL, attempts = 0, next_attempt_at = :at, updated_at = :at " +
                "WHERE org_id = :org AND order_id = :o AND status = 'REJECTED' AND request IS NOT NULL AND NOT credit_note_needed",
        ).bind("at", now.utc()).bind("org", organizationId).bind("o", orderId).fetch().awaitRowsUpdated() == 1L

    /** Nunca intentada: se anula y no hay factura. Enviada o quizá enviada: hace falta la nota de crédito. Rechazada: ya no se reintenta. */
    override suspend fun refunded(organizationId: UUID, orderId: UUID, now: Instant) {
        val never = "(status = 'REJECTED' OR (status = 'PENDING' AND attempts = 0))"
        db.sql(
            "UPDATE invoicing_document SET " +
                "credit_note_needed = status IN ('SENT','AUTHORIZED') OR (status = 'PENDING' AND attempts > 0), " +
                "status = CASE WHEN $never THEN 'CANCELLED' ELSE status END, " +
                "request = CASE WHEN $never THEN NULL ELSE request END, updated_at = :at " +
                "WHERE org_id = :org AND order_id = :o",
        ).bind("at", now.utc()).bind("org", organizationId).bind("o", orderId).fetch().awaitRowsUpdated()
    }

    override suspend fun claimDueCreditNotes(limit: Int, now: Instant, lease: Duration): List<InvoiceDocument> =
        db.sql(
            "UPDATE invoicing_document SET credit_next_attempt_at = :until WHERE order_id IN (SELECT order_id FROM invoicing_document " +
                "WHERE credit_note_needed AND status = 'AUTHORIZED' AND (credit_status IS NULL OR credit_status = 'SENT') AND (credit_next_attempt_at IS NULL OR credit_next_attempt_at <= :now) " +
                "ORDER BY credit_next_attempt_at NULLS FIRST LIMIT :n FOR UPDATE SKIP LOCKED) RETURNING *",
        ).bind("until", (now + lease).utc()).bind("now", now.utc()).bind("n", limit).map { r, _ -> document(r) }.flow().toList()

    override suspend fun creditSent(orderId: UUID, externalId: UUID, accessKey: String?, nextAt: Instant) {
        db.sql("UPDATE invoicing_document SET credit_status = 'SENT', credit_external_id = :e, credit_access_key = :k, credit_error = NULL, credit_attempts = 0, credit_next_attempt_at = :at, updated_at = :at WHERE order_id = :o")
            .bind("e", externalId).bindOrNull("k", accessKey, String::class.java).bind("at", nextAt.utc()).bind("o", orderId).fetch().awaitRowsUpdated()
    }

    override suspend fun creditRetryAt(orderId: UUID, error: String?, at: Instant) {
        db.sql("UPDATE invoicing_document SET credit_attempts = credit_attempts + 1, credit_error = :e, credit_next_attempt_at = :at WHERE order_id = :o")
            .bindOrNull("e", error, String::class.java).bind("at", at.utc()).bind("o", orderId).fetch().awaitRowsUpdated()
    }

    override suspend fun creditClose(orderId: UUID, status: CreditStatus, error: String?, now: Instant) {
        val erase = if (status == CreditStatus.AUTHORIZED) ", request = NULL" else ""
        db.sql("UPDATE invoicing_document SET credit_status = :st, credit_error = :e, updated_at = :at$erase WHERE order_id = :o")
            .bind("st", status.name).bindOrNull("e", error, String::class.java).bind("at", now.utc()).bind("o", orderId).fetch().awaitRowsUpdated()
    }

    /** Si facturación llegó a crearla, la nueva emisión necesita otra clave. */
    override suspend fun reopenCredit(organizationId: UUID, orderId: UUID, now: Instant): Boolean =
        db.sql(
            "UPDATE invoicing_document SET credit_status = NULL, credit_round = credit_round + CASE WHEN credit_external_id IS NULL THEN 0 ELSE 1 END, credit_external_id = NULL, " +
                "credit_access_key = NULL, credit_error = NULL, credit_attempts = 0, credit_next_attempt_at = :at, updated_at = :at " +
                "WHERE org_id = :org AND order_id = :o AND credit_status = 'REJECTED' AND request IS NOT NULL",
        ).bind("at", now.utc()).bind("org", organizationId).bind("o", orderId).fetch().awaitRowsUpdated() == 1L

    override suspend fun purgeRequests(before: Instant) {
        db.sql("UPDATE invoicing_document SET request = NULL WHERE status = 'AUTHORIZED' AND request IS NOT NULL AND updated_at < :b").bind("b", before.utc()).fetch().awaitRowsUpdated()
    }
}
