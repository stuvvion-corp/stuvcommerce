package org.stuvvion.stuvcommerce.notifications.application.service

import java.time.Clock
import java.time.Duration
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.slf4j.LoggerFactory
import org.stuvvion.stuvcommerce.notifications.api.NoticeLine
import org.stuvvion.stuvcommerce.notifications.api.NotificationsApi
import org.stuvvion.stuvcommerce.notifications.api.OrderEvent
import org.stuvvion.stuvcommerce.notifications.api.OrderNotice
import org.stuvvion.stuvcommerce.notifications.application.port.input.ManageMailSettings
import org.stuvvion.stuvcommerce.notifications.application.port.output.Delivery
import org.stuvvion.stuvcommerce.notifications.application.port.output.MailRepository
import org.stuvvion.stuvcommerce.notifications.application.port.output.MailSender
import org.stuvvion.stuvcommerce.notifications.domain.model.Mail
import org.stuvvion.stuvcommerce.notifications.domain.model.MailContent
import org.stuvvion.stuvcommerce.notifications.domain.model.MailKind
import org.stuvvion.stuvcommerce.notifications.domain.model.MailSettings
import org.stuvvion.stuvcommerce.notifications.domain.model.retryDelay
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.stores.api.StoreDirectory

/** Correos de los pedidos. Cola propia, aparte del outbox: un proveedor de correo caído no debe retrasar los demás eventos. */
class NotificationService(private val repo: MailRepository, private val sender: MailSender, private val stores: StoreDirectory, private val clock: Clock) : NotificationsApi, ManageMailSettings {
    private val log = LoggerFactory.getLogger(javaClass)
    override val available: Boolean get() = sender.configured

    override suspend fun order(organizationId: UUID, event: OrderEvent, notice: OrderNotice) {
        // Sin proveedor no se acumulan: al configurarlo saldrían avisos de pedidos viejos.
        if (!sender.configured) return
        val settings = get(organizationId)
        val store = stores.primary(organizationId)
        val name = settings.senderName ?: store?.name ?: "StuvCommerce"
        val texts = MailTexts.of(store?.defaultLocale)
        suspend fun enqueue(kind: MailKind, to: String, replyTo: String?) =
            repo.enqueue(Mail(UUID.randomUUID(), organizationId, notice.orderId, kind, to, name, replyTo, texts.render(kind, name, notice, replyTo != null), 0, clock.instant()))

        if (settings.customerEmails) enqueue(MailKind.valueOf(event.name), notice.customerEmail, settings.contactEmail)
        if (event == OrderEvent.CONFIRMED && settings.merchantEmails && settings.contactEmail != null) enqueue(MailKind.NEW_ORDER, settings.contactEmail, notice.customerEmail)
    }

    override suspend fun passwordReset(organizationId: UUID, email: String, code: String) {
        account(organizationId, UUID.randomUUID(), MailKind.PASSWORD_RESET, email) { name, texts -> texts.passwordReset(name, code) }
    }

    override suspend fun cartReminderOrganizations(): List<UUID> = if (sender.configured) repo.cartReminderOrganizations() else emptyList()

    override suspend fun cartReminder(organizationId: UUID, cartId: UUID, email: String, lines: List<NoticeLine>, currency: String) {
        account(organizationId, cartId, MailKind.CART_REMINDER, email) { name, texts -> texts.cartReminder(name, lines, currency) }
    }

    private suspend fun account(organizationId: UUID, reference: UUID, kind: MailKind, to: String, content: (String, MailTexts) -> MailContent) {
        if (!sender.configured) return
        val settings = get(organizationId)
        val store = stores.primary(organizationId)
        val name = settings.senderName ?: store?.name ?: "StuvCommerce"
        repo.enqueue(Mail(UUID.randomUUID(), organizationId, reference, kind, to, name, settings.contactEmail, content(name, MailTexts.of(store?.defaultLocale)), 0, clock.instant()))
    }

    /** Envía los que tocan. Devuelve cuántos salieron. */
    suspend fun deliverDue(limit: Int): Int {
        if (!sender.configured) return 0
        return repo.claimDue(limit, clock.instant(), LEASE).count { mail ->
            val delivery = sender.send(mail)
            val delay = if (delivery == Delivery.RETRY) retryDelay(mail.attempts + 1) else null
            if (delay != null) repo.retryAt(mail.id, clock.instant() + delay) else repo.close(mail.id, delivery == Delivery.SENT, clock.instant())
            if (delivery != Delivery.SENT && delay == null) log.warn("order mail given up kind={} org={} order={}", mail.kind, mail.organizationId, mail.orderId)
            delivery == Delivery.SENT
        }
    }

    override suspend fun get(organizationId: UUID): MailSettings = repo.settings(organizationId) ?: MailSettings()

    override suspend fun save(organizationId: UUID, settings: MailSettings): MailSettings {
        val clean = settings.copy(contactEmail = settings.contactEmail?.trim()?.lowercase()?.ifEmpty { null }, senderName = settings.senderName?.trim()?.ifEmpty { null })
        if (clean.contactEmail != null && (clean.contactEmail.length > 254 || !EMAIL.matches(clean.contactEmail))) throw InvalidInputException("contactEmail is not a valid email address")
        if (clean.senderName != null && (clean.senderName.length > 80 || clean.senderName.any { it.isISOControl() || it in "<>\"" })) throw InvalidInputException("senderName must have at most 80 characters and no < > or quotes")
        repo.saveSettings(organizationId, clean, clock.instant().truncatedTo(ChronoUnit.MICROS))
        return clean
    }

    private companion object { val LEASE: Duration = Duration.ofMinutes(5); val EMAIL = Regex("[^\\s@<>\",;]+@[^\\s@<>\",;]+\\.[^\\s@<>\",;]+") }
}
