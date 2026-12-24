package org.stuvvion.stuvcommerce.giftcards.application.service

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardBalance
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardIssue
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardsApi
import org.stuvvion.stuvcommerce.giftcards.application.port.input.IssuedGiftCard
import org.stuvvion.stuvcommerce.giftcards.application.port.input.ManageGiftCards
import org.stuvvion.stuvcommerce.giftcards.application.port.output.GiftCardRepository
import org.stuvvion.stuvcommerce.giftcards.domain.model.GiftCard
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

class GiftCardService(private val repo: GiftCardRepository, private val tx: TransactionRunner, private val clock: Clock) : ManageGiftCards, GiftCardsApi {
    private val random = SecureRandom()

    override suspend fun list(organizationId: UUID): List<GiftCard> = repo.list(organizationId, 500)

    override suspend fun issue(organizationId: UUID, amountCents: Long, currency: String, expiresAt: Instant?, note: String?): IssuedGiftCard {
        val cur = currency.trim().uppercase()
        if (amountCents !in 1..MAX_CENTS) throw InvalidInputException("amountCents must be between 1 and $MAX_CENTS")
        if (cur.length != 3 || !cur.all { it in 'A'..'Z' }) throw InvalidInputException("invalid currency")
        if (expiresAt != null && expiresAt <= clock.instant()) throw InvalidInputException("expiresAt must be in the future")
        val clean = note?.trim()?.ifEmpty { null }
        if (clean != null && clean.length > 200) throw InvalidInputException("note is too long")
        // 16 símbolos de un alfabeto de 32 son 80 bits: no se puede adivinar probando.
        val raw = String(CharArray(16) { ALPHABET[random.nextInt(ALPHABET.length)] })
        val card = GiftCard(UUID.randomUUID(), organizationId, raw.takeLast(4), cur, amountCents, amountCents, true, expiresAt, clean, clock.instant())
        repo.insert(card, hash(raw))
        return IssuedGiftCard(card, raw.chunked(4).joinToString("-"))
    }

    override suspend fun setActive(organizationId: UUID, id: UUID, active: Boolean): GiftCard {
        if (!repo.setActive(organizationId, id, active)) throw NotFoundException("gift card not found")
        return repo.find(organizationId, id)!!
    }

    override suspend fun balance(organizationId: UUID, code: String, currency: String): GiftCardBalance {
        val card = byCode(organizationId, code) ?: return GiftCardBalance.Rejected(GiftCardIssue.UNKNOWN)
        return card.issue(clock.instant(), currency)?.let { GiftCardBalance.Rejected(it) } ?: GiftCardBalance.Usable(card.balanceCents)
    }

    override suspend fun redeem(organizationId: UUID, ref: UUID, code: String, currency: String, amountCents: Long) = tx.inTransaction {
        val card = byCode(organizationId, code) ?: throw rejected(GiftCardIssue.UNKNOWN)
        card.issue(clock.instant(), currency)?.let { throw rejected(it) }
        if (!repo.insertRedemption(organizationId, ref, card.id, amountCents, clock.instant())) return@inTransaction
        if (!repo.take(card.id, amountCents)) throw ConflictException("gift_card_balance_changed")
    }

    override suspend fun release(organizationId: UUID, ref: UUID) = tx.inTransaction { repo.giveBack(organizationId, ref, clock.instant()) }

    private suspend fun byCode(org: UUID, code: String): GiftCard? {
        val raw = code.uppercase().filter { it.isLetterOrDigit() }
        return if (raw.length == 16) repo.findByHash(org, hash(raw)) else null
    }

    private fun hash(raw: String) = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun rejected(issue: GiftCardIssue) = ConflictException("gift_card_${issue.name.lowercase()}")

    private companion object {
        /** Sin 0/O ni 1/I, que se confunden al copiarlos. */
        const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        const val MAX_CENTS = 1_000_000_00L
    }
}
