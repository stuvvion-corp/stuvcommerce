package org.stuvvion.stuvcommerce.payments.application.port.output

import java.util.UUID

sealed interface WebhookVerification {
    data class Authentic(val transactionId: String) : WebhookVerification
    data object Rejected : WebhookVerification
}

/** Comprueba que un aviso viene de la pasarela y para la cuenta de esa organización. */
interface WebhookVerifier {
    suspend fun verify(organizationId: UUID, body: String): WebhookVerification
}
