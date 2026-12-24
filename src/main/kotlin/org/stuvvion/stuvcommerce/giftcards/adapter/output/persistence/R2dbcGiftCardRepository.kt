package org.stuvvion.stuvcommerce.giftcards.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.giftcards.application.port.output.GiftCardRepository
import org.stuvvion.stuvcommerce.giftcards.domain.model.GiftCard
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcGiftCardRepository(private val db: DatabaseClient) : GiftCardRepository {

    override suspend fun list(org: UUID, limit: Int): List<GiftCard> =
        db.sql("SELECT * FROM giftcards_card WHERE org_id = :org ORDER BY created_at DESC, id LIMIT :n").bind("org", org).bind("n", limit).map { r, _ -> r.toCard() }.flow().toList()

    override suspend fun find(org: UUID, id: UUID): GiftCard? =
        db.sql("SELECT * FROM giftcards_card WHERE org_id = :org AND id = :id").bind("org", org).bind("id", id).map { r, _ -> r.toCard() }.awaitOneOrNull()

    override suspend fun findByHash(org: UUID, codeHash: String): GiftCard? =
        db.sql("SELECT * FROM giftcards_card WHERE org_id = :org AND code_hash = :h").bind("org", org).bind("h", codeHash).map { r, _ -> r.toCard() }.awaitOneOrNull()

    override suspend fun insert(card: GiftCard, codeHash: String) {
        db.sql(
            "INSERT INTO giftcards_card (id, org_id, code_hash, code_last4, currency, initial_cents, balance_cents, active, expires_at, note, created_at) " +
                "VALUES (:id,:org,:h,:l4,:cur,:ini,:bal,:act,:exp,:note,:at)",
        ).bind("id", card.id).bind("org", card.organizationId).bind("h", codeHash).bind("l4", card.codeLast4).bind("cur", card.currency).bind("ini", card.initialCents)
            .bind("bal", card.balanceCents).bind("act", card.active).bindOrNull("exp", card.expiresAt?.utc(), OffsetDateTime::class.java).bindOrNull("note", card.note, String::class.java)
            .bind("at", card.createdAt.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun setActive(org: UUID, id: UUID, active: Boolean): Boolean =
        db.sql("UPDATE giftcards_card SET active = :a WHERE org_id = :org AND id = :id").bind("a", active).bind("org", org).bind("id", id).fetch().awaitRowsUpdated() == 1L

    override suspend fun insertRedemption(org: UUID, ref: UUID, cardId: UUID, amountCents: Long, now: Instant): Boolean =
        db.sql("INSERT INTO giftcards_movement (org_id, ref, kind, card_id, amount_cents, created_at) VALUES (:org,:ref,'REDEEM',:c,:a,:at) ON CONFLICT DO NOTHING")
            .bind("org", org).bind("ref", ref).bind("c", cardId).bind("a", amountCents).bind("at", now.utc()).fetch().awaitRowsUpdated() == 1L

    override suspend fun take(cardId: UUID, amountCents: Long): Boolean =
        db.sql("UPDATE giftcards_card SET balance_cents = balance_cents - :a WHERE id = :c AND active AND balance_cents >= :a").bind("a", amountCents).bind("c", cardId).fetch().awaitRowsUpdated() == 1L

    override suspend fun giveBack(org: UUID, ref: UUID, now: Instant) {
        db.sql(
            "WITH back AS (INSERT INTO giftcards_movement (org_id, ref, kind, card_id, amount_cents, created_at) " +
                "SELECT org_id, ref, 'RETURN', card_id, amount_cents, :at FROM giftcards_movement WHERE org_id = :org AND ref = :ref AND kind = 'REDEEM' " +
                "ON CONFLICT DO NOTHING RETURNING card_id, amount_cents) " +
                "UPDATE giftcards_card c SET balance_cents = c.balance_cents + back.amount_cents FROM back WHERE c.id = back.card_id",
        ).bind("org", org).bind("ref", ref).bind("at", now.utc()).fetch().awaitRowsUpdated()
    }

    private fun Readable.toCard() = GiftCard(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("code_last4", String::class.java)!!, get("currency", String::class.java)!!.trim(),
        long("initial_cents")!!, long("balance_cents")!!, get("active", Boolean::class.javaObjectType)!!, instant("expires_at"), get("note", String::class.java), instant("created_at")!!,
    )
}
