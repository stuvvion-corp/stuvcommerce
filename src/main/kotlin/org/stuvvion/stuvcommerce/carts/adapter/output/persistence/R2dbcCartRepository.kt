package org.stuvvion.stuvcommerce.carts.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.carts.application.port.output.CartRepository
import org.stuvvion.stuvcommerce.carts.domain.model.Cart
import org.stuvvion.stuvcommerce.carts.domain.model.CartItem
import org.stuvvion.stuvcommerce.carts.domain.model.CartStatus
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc

class R2dbcCartRepository(private val db: DatabaseClient) : CartRepository {

    override suspend fun insert(cart: Cart, now: Instant): Boolean =
        db.sql(
            "INSERT INTO cart_cart (id, org_id, store_id, customer_id, currency, status, created_at, updated_at) VALUES (:id,:org,:s,:c,:cur,:st,:at,:at) ON CONFLICT DO NOTHING",
        ).bind("id", cart.id).bind("org", cart.organizationId).bindOrNull("s", cart.storeId, UUID::class.java).bindOrNull("c", cart.customerId, UUID::class.java)
            .bind("cur", cart.currency).bind("st", cart.status.name).bind("at", now.utc()).fetch().awaitRowsUpdated() == 1L

    override suspend fun find(org: UUID, id: UUID): Cart? =
        db.sql("SELECT * FROM cart_cart WHERE org_id = :org AND id = :id").bind("org", org).bind("id", id).map { r, _ -> r.toCart() }.awaitOneOrNull()?.withItems()

    override suspend fun lock(org: UUID, id: UUID): Cart? =
        db.sql("SELECT * FROM cart_cart WHERE org_id = :org AND id = :id FOR UPDATE").bind("org", org).bind("id", id).map { r, _ -> r.toCart() }.awaitOneOrNull()?.withItems()

    override suspend fun findOpen(org: UUID, customerId: UUID, storeId: UUID?, currency: String): Cart? =
        db.sql("SELECT * FROM cart_cart WHERE org_id = :org AND customer_id = :c AND store_id IS NOT DISTINCT FROM CAST(:s AS uuid) AND currency = :cur AND status = 'OPEN'")
            .bind("org", org).bind("c", customerId).bindOrNull("s", storeId, UUID::class.java).bind("cur", currency).map { r, _ -> r.toCart() }.awaitOneOrNull()?.withItems()

    override suspend fun putItem(cartId: UUID, sku: String, quantity: Int, now: Instant) {
        db.sql("INSERT INTO cart_item (cart_id, sku, quantity, added_at) VALUES (:c,:sku,:q,:at) ON CONFLICT (cart_id, sku) DO UPDATE SET quantity = excluded.quantity")
            .bind("c", cartId).bind("sku", sku).bind("q", quantity).bind("at", now.utc()).fetch().awaitRowsUpdated()
    }

    override suspend fun removeItem(cartId: UUID, sku: String) {
        db.sql("DELETE FROM cart_item WHERE cart_id = :c AND sku = :sku").bind("c", cartId).bind("sku", sku).fetch().awaitRowsUpdated()
    }

    override suspend fun assign(org: UUID, id: UUID, customerId: UUID, now: Instant) {
        db.sql("UPDATE cart_cart SET customer_id = :c, updated_at = :at WHERE org_id = :org AND id = :id AND customer_id IS NULL")
            .bind("c", customerId).bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun markMerged(org: UUID, id: UUID, now: Instant) {
        db.sql("UPDATE cart_cart SET status = 'MERGED', updated_at = :at WHERE org_id = :org AND id = :id").bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun touch(org: UUID, id: UUID, now: Instant) {
        db.sql("UPDATE cart_cart SET updated_at = :at WHERE org_id = :org AND id = :id").bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun markCheckout(org: UUID, id: UUID, checkoutId: UUID, now: Instant) {
        db.sql("UPDATE cart_cart SET status = 'CHECKOUT', checkout_id = :ck, updated_at = :at WHERE org_id = :org AND id = :id AND status = 'OPEN'")
            .bind("ck", checkoutId).bind("at", now.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated()
    }

    override suspend fun findByCheckout(org: UUID, checkoutId: UUID): Cart? =
        db.sql("SELECT * FROM cart_cart WHERE org_id = :org AND checkout_id = :ck FOR UPDATE").bind("org", org).bind("ck", checkoutId).map { r, _ -> r.toCart() }.awaitOneOrNull()?.withItems()

    override suspend fun reopen(org: UUID, checkoutId: UUID, now: Instant) {
        db.sql("UPDATE cart_cart SET status = 'OPEN', checkout_id = NULL, updated_at = :at WHERE org_id = :org AND checkout_id = :ck AND status = 'CHECKOUT'")
            .bind("at", now.utc()).bind("org", org).bind("ck", checkoutId).fetch().awaitRowsUpdated()
    }

    override suspend fun claimIdle(org: UUID, after: Instant, before: Instant, now: Instant, limit: Int): List<Cart> =
        db.sql(
            "UPDATE cart_cart SET reminded_at = :now WHERE id IN (SELECT c.id FROM cart_cart c WHERE c.org_id = :org AND c.status = 'OPEN' AND c.customer_id IS NOT NULL AND c.reminded_at IS NULL " +
                "AND c.updated_at < :before AND c.updated_at > :after AND EXISTS (SELECT 1 FROM cart_item i WHERE i.cart_id = c.id) ORDER BY c.updated_at LIMIT :n FOR UPDATE SKIP LOCKED) RETURNING *",
        ).bind("now", now.utc()).bind("org", org).bind("before", before.utc()).bind("after", after.utc()).bind("n", limit).map { r, _ -> r.toCart() }.flow().toList().map { it.withItems() }

    override suspend fun convert(org: UUID, checkoutId: UUID, now: Instant) {
        db.sql("UPDATE cart_cart SET status = 'CONVERTED', updated_at = :at WHERE org_id = :org AND checkout_id = :ck AND status = 'CHECKOUT'")
            .bind("at", now.utc()).bind("org", org).bind("ck", checkoutId).fetch().awaitRowsUpdated()
    }

    private suspend fun Cart.withItems(): Cart = copy(
        items = db.sql("SELECT sku, quantity FROM cart_item WHERE cart_id = :c ORDER BY added_at, sku").bind("c", id)
            .map { r, _ -> CartItem(r.get("sku", String::class.java)!!, r.get("quantity", Int::class.javaObjectType)!!) }.flow().toList(),
    )

    private fun Readable.toCart() = Cart(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("store_id", UUID::class.java), get("customer_id", UUID::class.java),
        get("currency", String::class.java)!!.trim(), CartStatus.valueOf(get("status", String::class.java)!!), get("checkout_id", UUID::class.java), emptyList(), instant("updated_at")!!,
    )
}
