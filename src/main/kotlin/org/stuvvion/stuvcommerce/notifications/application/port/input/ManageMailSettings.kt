package org.stuvvion.stuvcommerce.notifications.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.notifications.domain.model.MailSettings

interface ManageMailSettings {
    /** false: esta instalación no tiene proveedor de correo y no se envía nada. */
    val available: Boolean
    suspend fun get(organizationId: UUID): MailSettings
    suspend fun save(organizationId: UUID, settings: MailSettings): MailSettings
}
