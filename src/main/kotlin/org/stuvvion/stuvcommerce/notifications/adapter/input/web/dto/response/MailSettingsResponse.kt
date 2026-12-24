package org.stuvvion.stuvcommerce.notifications.adapter.input.web.dto.response

import org.stuvvion.stuvcommerce.notifications.domain.model.MailSettings

/** `available` es false si el servidor no tiene proveedor de correo: no se envía nada. */
data class MailSettingsResponse(val available: Boolean, val contactEmail: String?, val senderName: String?, val customerEmails: Boolean, val merchantEmails: Boolean, val cartReminders: Boolean)

fun MailSettings.toResponse(available: Boolean) = MailSettingsResponse(available, contactEmail, senderName, customerEmails, merchantEmails, cartReminders)
