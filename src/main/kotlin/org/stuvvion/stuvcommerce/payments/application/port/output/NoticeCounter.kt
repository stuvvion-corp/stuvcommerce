package org.stuvvion.stuvcommerce.payments.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.payments.application.port.input.WebhookResult

/** Cuenta los avisos recibidos. Los dirigidos a una organización sin cuenta en la pasarela se ignoran. */
interface NoticeCounter {
    suspend fun count(organizationId: UUID, result: WebhookResult, now: Instant)
}
