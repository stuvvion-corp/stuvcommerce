package org.stuvvion.stuvcommerce.notifications.adapter.input.web.dto.request

import org.stuvvion.stuvcommerce.notifications.domain.model.MailSettings

/** `contactEmail` recibe los pedidos nuevos y las respuestas de los compradores. Sin `senderName` se usa el nombre de la tienda. */
data class MailSettingsRequest(val contactEmail: String? = null, val senderName: String? = null, val customerEmails: Boolean = true, val merchantEmails: Boolean = true, val cartReminders: Boolean? = null) {
    /** `cartReminders` ausente conserva el actual: las apps anteriores no lo envían. */
    fun toSettings(current: MailSettings) = MailSettings(contactEmail, senderName, customerEmails, merchantEmails, cartReminders ?: current.cartReminders)
}
