package org.stuvvion.stuvcommerce.giftcards.application.port.input

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.giftcards.domain.model.GiftCard

/** [code] solo existe en la respuesta de la emisión. */
data class IssuedGiftCard(val card: GiftCard, val code: String)

interface ManageGiftCards {
    suspend fun list(organizationId: UUID): List<GiftCard>
    suspend fun issue(organizationId: UUID, amountCents: Long, currency: String, expiresAt: Instant?, note: String?): IssuedGiftCard
    suspend fun setActive(organizationId: UUID, id: UUID, active: Boolean): GiftCard
}
