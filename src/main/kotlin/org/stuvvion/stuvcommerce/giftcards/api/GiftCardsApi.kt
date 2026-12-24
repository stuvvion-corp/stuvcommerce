package org.stuvvion.stuvcommerce.giftcards.api

import java.util.UUID

/** Por qué una tarjeta no se puede usar. */
enum class GiftCardIssue { UNKNOWN, INACTIVE, EXPIRED, EMPTY, CURRENCY_MISMATCH }

sealed interface GiftCardBalance {
    data class Usable(val balanceCents: Long) : GiftCardBalance
    data class Rejected(val issue: GiftCardIssue) : GiftCardBalance
}

interface GiftCardsApi {
    /** Saldo disponible, sin gastarlo. */
    suspend fun balance(organizationId: UUID, code: String, currency: String): GiftCardBalance
    /** Gasta [amountCents] para esta compra ([ref] = id de la saga). Va en la transacción que la crea; lanza conflicto si no alcanza. Idempotente. */
    suspend fun redeem(organizationId: UUID, ref: UUID, code: String, currency: String, amountCents: Long)
    /** La compra falló o se reembolsó: el saldo vuelve a la tarjeta. Idempotente. */
    suspend fun release(organizationId: UUID, ref: UUID)
}
