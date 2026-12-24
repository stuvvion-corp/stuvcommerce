package org.stuvvion.stuvcommerce.notifications.application.port.output

import java.time.Duration
import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.notifications.domain.model.Mail
import org.stuvvion.stuvcommerce.notifications.domain.model.MailSettings

enum class Delivery { SENT, RETRY, REJECTED }

interface MailSender {
    val configured: Boolean
    /** Idempotente por `mail.id`. No lanza: el fallo es el resultado. */
    suspend fun send(mail: Mail): Delivery
}

interface MailRepository {
    /** No hace nada si ese correo del pedido ya existe. */
    suspend fun enqueue(mail: Mail)
    /** Aparta los que toca enviar durante [lease], para que dos instancias no envíen el mismo. */
    suspend fun claimDue(limit: Int, now: Instant, lease: Duration): List<Mail>
    suspend fun retryAt(id: UUID, at: Instant)
    /** Cierra el correo y borra el destinatario y el contenido. */
    suspend fun close(id: UUID, sent: Boolean, now: Instant)
    suspend fun cartReminderOrganizations(): List<UUID>
    suspend fun settings(organizationId: UUID): MailSettings?
    suspend fun saveSettings(organizationId: UUID, settings: MailSettings, now: Instant)
}
