package org.stuvvion.stuvcommerce.storefront.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc
import org.stuvvion.stuvcommerce.storefront.application.port.output.StoreKeyRepository
import org.stuvvion.stuvcommerce.storefront.domain.model.StoreKey

class R2dbcStoreKeyRepository(private val db: DatabaseClient) : StoreKeyRepository {
    override suspend fun insert(k: StoreKey) {
        db.sql("INSERT INTO storefront_key (id, org_id, label, key_hash, created_at, store_id) VALUES (:id,:org,:l,:h,:at,:store)")
            .bind("id", k.id).bind("org", k.organizationId).bind("l", k.label).bind("h", k.keyHash).bind("at", k.createdAt.utc())
            .bindOrNull("store", k.storeId, UUID::class.java).fetch().awaitRowsUpdated()
    }
    override suspend fun findActiveByHash(hash: String): StoreKey? =
        db.sql("SELECT * FROM storefront_key WHERE key_hash = :h AND revoked_at IS NULL").bind("h", hash).map { r, _ -> r.toKey() }.awaitOneOrNull()
    override suspend fun list(org: UUID): List<StoreKey> =
        db.sql("SELECT * FROM storefront_key WHERE org_id = :org ORDER BY created_at DESC").bind("org", org).map { r, _ -> r.toKey() }.flow().toList()
    override suspend fun revoke(org: UUID, id: UUID, at: Instant): Boolean =
        db.sql("UPDATE storefront_key SET revoked_at = :at WHERE org_id = :org AND id = :id AND revoked_at IS NULL").bind("at", at.utc()).bind("org", org).bind("id", id).fetch().awaitRowsUpdated() == 1L

    private fun Readable.toKey() = StoreKey(get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("label", String::class.java)!!, get("key_hash", String::class.java)!!, instant("created_at")!!, instant("revoked_at"), get("store_id", UUID::class.java))
}
