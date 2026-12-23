package org.stuvvion.stuvcommerce.promotions.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.dao.DuplicateKeyException
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.promotions.application.port.output.DiscountRepository
import org.stuvvion.stuvcommerce.promotions.domain.model.Discount
import org.stuvvion.stuvcommerce.promotions.domain.model.DiscountKind
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcDiscountRepository(private val db: DatabaseClient) : DiscountRepository {

    override suspend fun list(org: UUID): List<Discount> =
        db.sql("SELECT * FROM promotions_discount WHERE org_id = :org ORDER BY created_at DESC, id").bind("org", org).map { r, _ -> r.toDiscount() }.flow().toList()

    override suspend fun find(org: UUID, code: String): Discount? =
        db.sql("SELECT * FROM promotions_discount WHERE org_id = :org AND code = :c").bind("org", org).bind("c", code).map { r, _ -> r.toDiscount() }.awaitOneOrNull()

    override suspend fun insert(d: Discount): Boolean = write(
        d, "INSERT INTO promotions_discount (id, org_id, code, kind, percent, amount_cents, currency, min_subtotal_cents, usage_limit, once_per_customer, starts_at, ends_at, active, created_at) " +
            "VALUES (:id,:org,:code,:kind,:pct,:amt,:cur,:min,:lim,:once,:from,:to,:act,:at)",
    ) { it.bind("at", d.createdAt.utc()) }

    override suspend fun update(d: Discount): Boolean = write(
        d, "UPDATE promotions_discount SET code = :code, kind = :kind, percent = :pct, amount_cents = :amt, currency = :cur, min_subtotal_cents = :min, usage_limit = :lim, " +
            "once_per_customer = :once, starts_at = :from, ends_at = :to, active = :act WHERE org_id = :org AND id = :id",
    ) { it }

    private suspend fun write(d: Discount, sql: String, more: (DatabaseClient.GenericExecuteSpec) -> DatabaseClient.GenericExecuteSpec): Boolean = try {
        db.sql(sql).bind("id", d.id).bind("org", d.organizationId).bind("code", d.code).bind("kind", d.kind.name).bindOrNull("pct", d.percent, Int::class.javaObjectType)
            .bindOrNull("amt", d.amountCents, Long::class.javaObjectType).bindOrNull("cur", d.currency, String::class.java).bind("min", d.minSubtotalCents)
            .bindOrNull("lim", d.usageLimit, Int::class.javaObjectType).bind("once", d.oncePerCustomer).bindOrNull("from", d.startsAt?.utc(), OffsetDateTime::class.java)
            .bindOrNull("to", d.endsAt?.utc(), OffsetDateTime::class.java).bind("act", d.active).let(more).fetch().awaitRowsUpdated() == 1L
    } catch (_: DuplicateKeyException) { false }

    override suspend fun usedBy(discountId: UUID, email: String, exceptRef: UUID?): Boolean =
        db.sql("SELECT EXISTS (SELECT 1 FROM promotions_redemption WHERE discount_id = :d AND customer_email = :e AND (CAST(:ref AS uuid) IS NULL OR ref <> :ref)) AS used")
            .bind("d", discountId).bind("e", email).bindOrNull("ref", exceptRef, UUID::class.java).map { r, _ -> r.get("used", Boolean::class.javaObjectType)!! }.awaitOne()

    override suspend fun insertRedemption(org: UUID, ref: UUID, discountId: UUID, email: String, now: Instant): Boolean =
        db.sql("INSERT INTO promotions_redemption (org_id, ref, discount_id, customer_email, created_at) VALUES (:org,:ref,:d,:e,:at) ON CONFLICT DO NOTHING")
            .bind("org", org).bind("ref", ref).bind("d", discountId).bind("e", email).bind("at", now.utc()).fetch().awaitRowsUpdated() == 1L

    override suspend fun takeUse(discountId: UUID): Boolean =
        db.sql("UPDATE promotions_discount SET used = used + 1 WHERE id = :d AND active AND (usage_limit IS NULL OR used < usage_limit)").bind("d", discountId).fetch().awaitRowsUpdated() == 1L

    override suspend fun release(org: UUID, ref: UUID) {
        val d = db.sql("DELETE FROM promotions_redemption WHERE org_id = :org AND ref = :ref RETURNING discount_id").bind("org", org).bind("ref", ref)
            .map { r, _ -> r.get("discount_id", UUID::class.java)!! }.awaitOneOrNull() ?: return
        db.sql("UPDATE promotions_discount SET used = used - 1 WHERE id = :d").bind("d", d).fetch().awaitRowsUpdated()
    }

    private fun Readable.toDiscount() = Discount(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("code", String::class.java)!!, DiscountKind.valueOf(get("kind", String::class.java)!!),
        get("percent", Int::class.javaObjectType), long("amount_cents"), get("currency", String::class.java)?.trim(), long("min_subtotal_cents")!!, get("usage_limit", Int::class.javaObjectType),
        get("once_per_customer", Boolean::class.javaObjectType)!!, instant("starts_at"), instant("ends_at"), get("active", Boolean::class.javaObjectType)!!,
        get("used", Int::class.javaObjectType)!!, instant("created_at")!!,
    )
}
