package org.stuvvion.stuvcommerce.giftcards.adapter.input.web.dto.response

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.giftcards.domain.model.GiftCard

/** `code` solo viene al emitir la tarjeta: después no se puede recuperar. */
data class GiftCardResponse(
    val id: UUID, val codeLast4: String, val currency: String, val initialCents: Long, val balanceCents: Long, val active: Boolean,
    val expiresAt: Instant?, val note: String?, val createdAt: Instant, val code: String? = null,
)
fun GiftCard.toResponse(code: String? = null) = GiftCardResponse(id, codeLast4, currency, initialCents, balanceCents, active, expiresAt, note, createdAt, code)
