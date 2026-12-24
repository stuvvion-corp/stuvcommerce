package org.stuvvion.stuvcommerce.giftcards.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.giftcards.domain.model.GiftCard

interface GiftCardRepository {
    suspend fun list(org: UUID, limit: Int): List<GiftCard>
    suspend fun find(org: UUID, id: UUID): GiftCard?
    suspend fun findByHash(org: UUID, codeHash: String): GiftCard?
    suspend fun insert(card: GiftCard, codeHash: String)
    suspend fun setActive(org: UUID, id: UUID, active: Boolean): Boolean
    /** false si esta compra ya había gastado. */
    suspend fun insertRedemption(org: UUID, ref: UUID, cardId: UUID, amountCents: Long, now: Instant): Boolean
    /** Resta solo si queda saldo suficiente. */
    suspend fun take(cardId: UUID, amountCents: Long): Boolean
    /** Devuelve a la tarjeta lo que gastó esta compra, una sola vez. */
    suspend fun giveBack(org: UUID, ref: UUID, now: Instant)
}
