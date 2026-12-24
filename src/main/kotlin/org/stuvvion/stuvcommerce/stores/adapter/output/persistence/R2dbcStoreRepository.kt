package org.stuvvion.stuvcommerce.stores.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.math.BigDecimal
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.dao.DuplicateKeyException
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc
import org.stuvvion.stuvcommerce.shared.domain.Currency
import org.stuvvion.stuvcommerce.stores.application.port.output.StoreRepository
import org.stuvvion.stuvcommerce.stores.domain.model.Store
import org.stuvvion.stuvcommerce.stores.domain.model.StoreStatus

class R2dbcStoreRepository(private val db: DatabaseClient) : StoreRepository {

    override suspend fun insert(s: Store): Boolean = try {
        db.sql(
            "INSERT INTO store_store (id, org_id, code, name, status, default_currency, default_locale, timezone, created_at, updated_at) " +
                "VALUES (:id,:org,:code,:name,:status,:cur,:loc,:tz,:c,:u)",
        )
            .bind("id", s.id).bind("org", s.organizationId).bind("code", s.code).bind("name", s.name).bind("status", s.status.name)
            .bind("cur", s.defaultCurrency.code).bind("loc", s.defaultLocale).bind("tz", s.timezone).bind("c", s.createdAt.utc()).bind("u", s.updatedAt.utc())
            .fetch().awaitRowsUpdated()
        true
    } catch (e: DuplicateKeyException) { false }

    override suspend fun update(s: Store) {
        db.sql("UPDATE store_store SET name = :name, status = :status, default_currency = :cur, default_locale = :loc, timezone = :tz, display_rates = :rates, updated_at = :u WHERE org_id = :org AND id = :id")
            .bind("name", s.name).bind("status", s.status.name).bind("cur", s.defaultCurrency.code).bind("loc", s.defaultLocale).bind("tz", s.timezone)
            .bind("u", s.updatedAt.utc()).bind("rates", s.displayRates.entries.joinToString(",") { "${it.key}:${it.value.toPlainString()}" }).bind("org", s.organizationId).bind("id", s.id).fetch().awaitRowsUpdated()
    }

    override suspend fun find(organizationId: UUID, id: UUID): Store? =
        db.sql("SELECT * FROM store_store WHERE org_id = :org AND id = :id").bind("org", organizationId).bind("id", id).map { r, _ -> r.toStore() }.awaitOneOrNull()

    override suspend fun list(organizationId: UUID): List<Store> =
        db.sql("SELECT * FROM store_store WHERE org_id = :org ORDER BY created_at, code").bind("org", organizationId).map { r, _ -> r.toStore() }.flow().toList()

    override suspend fun count(organizationId: UUID): Long =
        db.sql("SELECT count(*) AS n FROM store_store WHERE org_id = :org").bind("org", organizationId).map { r, _ -> r.get("n", Long::class.javaObjectType)!! }.awaitOne()

    private fun Readable.toStore() = Store(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("code", String::class.java)!!, get("name", String::class.java)!!,
        StoreStatus.valueOf(get("status", String::class.java)!!), Currency(get("default_currency", String::class.java)!!.trim()),
        get("default_locale", String::class.java)!!, get("timezone", String::class.java)!!, instant("created_at")!!, instant("updated_at")!!,
        get("display_rates", String::class.java)!!.split(",").filter { it.isNotEmpty() }.associate { it.substringBefore(":") to BigDecimal(it.substringAfter(":")) },
    )
}
