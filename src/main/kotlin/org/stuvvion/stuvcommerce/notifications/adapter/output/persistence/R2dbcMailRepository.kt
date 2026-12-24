package org.stuvvion.stuvcommerce.notifications.adapter.output.persistence

import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.notifications.application.port.output.MailRepository
import org.stuvvion.stuvcommerce.notifications.domain.model.Mail
import org.stuvvion.stuvcommerce.notifications.domain.model.MailContent
import org.stuvvion.stuvcommerce.notifications.domain.model.MailKind
import org.stuvvion.stuvcommerce.notifications.domain.model.MailSettings
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcMailRepository(private val db: DatabaseClient) : MailRepository {

    override suspend fun enqueue(mail: Mail) {
        db.sql(
            "INSERT INTO notifications_mail (id, org_id, order_id, kind, status, recipient, sender_name, reply_to, subject, html, body_text, attempts, next_attempt_at, created_at) " +
                "VALUES (:id,:org,:o,:k,'PENDING',:to,:sn,:rt,:s,:h,:t,0,:at,:at) ON CONFLICT (org_id, order_id, kind) DO NOTHING",
        ).bind("id", mail.id).bind("org", mail.organizationId).bind("o", mail.orderId).bind("k", mail.kind.name).bind("to", mail.to).bind("sn", mail.senderName)
            .bindOrNull("rt", mail.replyTo, String::class.java).bind("s", mail.content.subject).bind("h", mail.content.html).bind("t", mail.content.text).bind("at", mail.createdAt.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun claimDue(limit: Int, now: Instant, lease: Duration): List<Mail> =
        db.sql(
            "UPDATE notifications_mail SET next_attempt_at = :until WHERE id IN (SELECT id FROM notifications_mail WHERE status = 'PENDING' AND next_attempt_at <= :now " +
                "ORDER BY next_attempt_at LIMIT :n FOR UPDATE SKIP LOCKED) RETURNING *",
        ).bind("until", (now + lease).utc()).bind("now", now.utc()).bind("n", limit).map { r, _ ->
            fun text(c: String) = r.get(c, String::class.java)!!
            Mail(
                r.get("id", UUID::class.java)!!, r.get("org_id", UUID::class.java)!!, r.get("order_id", UUID::class.java)!!, MailKind.valueOf(text("kind")), text("recipient"), text("sender_name"),
                r.get("reply_to", String::class.java), MailContent(text("subject"), text("html"), text("body_text")), r.get("attempts", Int::class.javaObjectType)!!, r.instant("created_at")!!,
            )
        }.flow().toList()

    override suspend fun retryAt(id: UUID, at: Instant) {
        db.sql("UPDATE notifications_mail SET attempts = attempts + 1, next_attempt_at = :at WHERE id = :id").bind("at", at.utc()).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun close(id: UUID, sent: Boolean, now: Instant) {
        db.sql("UPDATE notifications_mail SET status = :st, attempts = attempts + 1, closed_at = :at, recipient = NULL, reply_to = NULL, subject = NULL, html = NULL, body_text = NULL WHERE id = :id")
            .bind("st", if (sent) "SENT" else "FAILED").bind("at", now.utc()).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun cartReminderOrganizations(): List<UUID> =
        db.sql("SELECT org_id FROM notifications_settings WHERE cart_reminders").map { r, _ -> r.get("org_id", UUID::class.java)!! }.flow().toList()

    override suspend fun settings(organizationId: UUID): MailSettings? =
        db.sql("SELECT * FROM notifications_settings WHERE org_id = :org").bind("org", organizationId).map { r, _ ->
            MailSettings(r.get("contact_email", String::class.java), r.get("sender_name", String::class.java), r.get("customer_emails", Boolean::class.javaObjectType)!!, r.get("merchant_emails", Boolean::class.javaObjectType)!!, r.get("cart_reminders", Boolean::class.javaObjectType)!!)
        }.awaitOneOrNull()

    override suspend fun saveSettings(organizationId: UUID, settings: MailSettings, now: Instant) {
        db.sql(
            "INSERT INTO notifications_settings (org_id, contact_email, sender_name, customer_emails, merchant_emails, cart_reminders, updated_at) VALUES (:org,:c,:s,:ce,:me,:cr,:at) " +
                "ON CONFLICT (org_id) DO UPDATE SET contact_email = :c, sender_name = :s, customer_emails = :ce, merchant_emails = :me, cart_reminders = :cr, updated_at = :at",
        ).bind("org", organizationId).bindOrNull("c", settings.contactEmail, String::class.java).bindOrNull("s", settings.senderName, String::class.java)
            .bind("ce", settings.customerEmails).bind("me", settings.merchantEmails).bind("cr", settings.cartReminders).bind("at", now.utc()).fetch().awaitRowsUpdated()
    }
}
