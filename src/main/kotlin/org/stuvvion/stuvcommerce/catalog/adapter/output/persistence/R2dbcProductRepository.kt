package org.stuvvion.stuvcommerce.catalog.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.util.UUID
import kotlinx.coroutines.flow.toList
import org.springframework.dao.DuplicateKeyException
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.catalog.application.port.output.ProductRepository
import org.stuvvion.stuvcommerce.catalog.domain.model.Product
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc
import org.stuvvion.stuvcommerce.shared.domain.Cents
import org.stuvvion.stuvcommerce.shared.domain.Currency

class R2dbcProductRepository(private val db: DatabaseClient) : ProductRepository {

    override suspend fun insert(p: Product): Boolean = try {
        db.sql("INSERT INTO catalog_product (id, org_id, sku, name, price_cents, currency, active, created_at) VALUES (:id,:org,:sku,:n,:p,:c,:a,:at)")
            .bind("id", p.id).bind("org", p.organizationId).bind("sku", p.sku).bind("n", p.name).bind("p", p.price.value)
            .bind("c", p.currency.code).bind("a", p.active).bind("at", p.createdAt.utc()).fetch().awaitRowsUpdated()
        true
    } catch (e: DuplicateKeyException) { false }

    override suspend fun update(p: Product) {
        db.sql("UPDATE catalog_product SET name = :n, price_cents = :p, active = :a WHERE org_id = :org AND sku = :sku")
            .bind("n", p.name).bind("p", p.price.value).bind("a", p.active).bind("org", p.organizationId).bind("sku", p.sku).fetch().awaitRowsUpdated()
    }

    override suspend fun find(organizationId: UUID, sku: String): Product? =
        db.sql("SELECT * FROM catalog_product WHERE org_id = :org AND sku = :sku").bind("org", organizationId).bind("sku", sku)
            .map { r, _ -> r.toProduct() }.awaitOneOrNull()

    override suspend fun list(organizationId: UUID, limit: Int, afterSku: String?, activeOnly: Boolean): List<Product> =
        db.sql("SELECT * FROM catalog_product WHERE org_id = :org AND (CAST(:after AS text) IS NULL OR sku > :after) AND (:activeOnly = false OR active) ORDER BY sku LIMIT :limit")
            .bind("org", organizationId).bind("limit", limit).bind("activeOnly", activeOnly).let { if (afterSku == null) it.bindNull("after", String::class.java) else it.bind("after", afterSku) }
            .map { r, _ -> r.toProduct() }.flow().toList()

    override suspend fun count(organizationId: UUID): Long =
        db.sql("SELECT count(*) AS n FROM catalog_product WHERE org_id = :org").bind("org", organizationId)
            .map { r, _ -> r.get("n", java.lang.Long::class.java)!!.toLong() }.awaitOne()

    private fun Readable.toProduct() = Product(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, get("sku", String::class.java)!!, get("name", String::class.java)!!,
        Cents(get("price_cents", java.lang.Long::class.java)!!.toLong()), Currency(get("currency", String::class.java)!!.trim()),
        get("active", java.lang.Boolean::class.java)!!.booleanValue(), instant("created_at")!!,
    )
}
