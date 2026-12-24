package org.stuvvion.stuvcommerce.catalog.adapter.output.persistence

import io.r2dbc.spi.Readable
import java.util.UUID
import kotlinx.coroutines.flow.toList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.springframework.dao.DuplicateKeyException
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.r2dbc.core.awaitOneOrNull
import org.springframework.r2dbc.core.awaitRowsUpdated
import org.springframework.r2dbc.core.flow
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductSort
import org.stuvvion.stuvcommerce.catalog.application.port.output.CatalogDuplicate
import org.stuvvion.stuvcommerce.catalog.application.port.output.ProductFilter
import org.stuvvion.stuvcommerce.catalog.application.port.output.ProductRepository
import org.stuvvion.stuvcommerce.catalog.application.port.output.SkuMatch
import org.stuvvion.stuvcommerce.catalog.domain.model.Product
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductImage
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductOption
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductStatus
import org.stuvvion.stuvcommerce.catalog.domain.model.Variant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.bindOrNull
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.instant
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.long
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.utc
import org.stuvvion.stuvcommerce.shared.domain.Cents
import org.stuvvion.stuvcommerce.shared.domain.Currency

class R2dbcProductRepository(private val db: DatabaseClient) : ProductRepository {

    override suspend fun insert(p: Product, searchText: String) {
        write(
            p, searchText,
            "INSERT INTO catalog_product (id, org_id, slug, name, description, brand, status, currency, options, images, seo_title, seo_description, search_text, created_at, updated_at, vat_percent) " +
                "VALUES (:id,:org,:slug,:name,:desc,:brand,:st,:cur,CAST(:opts AS jsonb),CAST(:imgs AS jsonb),:st1,:sd,:q,:at,:upd,:vat)",
        ) { it.bind("at", p.createdAt.utc()) }
        writeVariants(p)
        writeCategories(p)
    }

    override suspend fun update(p: Product, searchText: String) {
        write(
            p, searchText,
            "UPDATE catalog_product SET slug = :slug, name = :name, description = :desc, brand = :brand, status = :st, currency = :cur, options = CAST(:opts AS jsonb), images = CAST(:imgs AS jsonb), " +
                "seo_title = :st1, seo_description = :sd, search_text = :q, updated_at = :upd, vat_percent = :vat WHERE org_id = :org AND id = :id",
        ) { it }
        db.sql("DELETE FROM catalog_variant WHERE product_id = :p AND NOT (sku = ANY(:skus))").bind("p", p.id).bind("skus", p.variants.map { it.sku }.toTypedArray()).fetch().awaitRowsUpdated()
        writeVariants(p)
        db.sql("DELETE FROM catalog_product_category WHERE product_id = :p").bind("p", p.id).fetch().awaitRowsUpdated()
        writeCategories(p)
    }

    private suspend fun write(p: Product, searchText: String, sql: String, more: (DatabaseClient.GenericExecuteSpec) -> DatabaseClient.GenericExecuteSpec) {
        try {
            db.sql(sql).bind("id", p.id).bind("org", p.organizationId).bind("slug", p.slug).bind("name", p.name).bind("desc", p.description).bindOrNull("brand", p.brand, String::class.java)
                .bind("st", p.status.name).bind("cur", p.currency.code).bind("opts", optionsJson(p.options)).bind("imgs", imagesJson(p.images))
                .bindOrNull("st1", p.seoTitle, String::class.java).bindOrNull("sd", p.seoDescription, String::class.java).bind("q", searchText).bind("upd", p.updatedAt.utc())
                .bindOrNull("vat", p.vatPercent, Int::class.javaObjectType)
                .let(more).fetch().awaitRowsUpdated()
        } catch (_: DuplicateKeyException) { throw CatalogDuplicate("slug") }
    }

    /** Un SKU de otro producto no se toca: el UPDATE no afecta a ninguna fila. */
    private suspend fun writeVariants(p: Product) = p.variants.forEachIndexed { i, v ->
        val n = db.sql(
            "INSERT INTO catalog_variant (id, org_id, product_id, sku, price_cents, compare_at_cents, option_values, image_url, active, position) VALUES (:id,:org,:p,:sku,:price,:cmp,:vals,:img,:act,:pos) " +
                "ON CONFLICT (org_id, sku) DO UPDATE SET price_cents = excluded.price_cents, compare_at_cents = excluded.compare_at_cents, option_values = excluded.option_values, " +
                "image_url = excluded.image_url, active = excluded.active, position = excluded.position WHERE catalog_variant.product_id = excluded.product_id",
        ).bind("id", UUID.randomUUID()).bind("org", p.organizationId).bind("p", p.id).bind("sku", v.sku).bind("price", v.price.value).bindOrNull("cmp", v.compareAt?.value, Long::class.javaObjectType)
            .bind("vals", v.optionValues.toTypedArray()).bindOrNull("img", v.imageUrl, String::class.java).bind("act", v.active).bind("pos", i).fetch().awaitRowsUpdated()
        if (n == 0L) throw CatalogDuplicate("sku ${v.sku}")
    }

    private suspend fun writeCategories(p: Product) = p.categoryIds.forEach {
        db.sql("INSERT INTO catalog_product_category (product_id, category_id) VALUES (:p, :c)").bind("p", p.id).bind("c", it).fetch().awaitRowsUpdated()
    }

    override suspend fun find(organizationId: UUID, id: UUID): Product? = one("p.id = :v", organizationId, id)
    override suspend fun findBySlug(organizationId: UUID, slug: String): Product? = one("p.slug = :v", organizationId, slug)
    override suspend fun findBySku(organizationId: UUID, sku: String): SkuMatch? =
        one("p.id = (SELECT product_id FROM catalog_variant WHERE org_id = :org AND sku = :v)", organizationId, sku)?.let { p -> SkuMatch(p, p.variants.first { it.sku == sku }) }

    private suspend fun one(where: String, org: UUID, value: Any): Product? =
        db.sql("SELECT $COLUMNS FROM catalog_product p WHERE p.org_id = :org AND $where").bind("org", org).bind("v", value).map { r, _ -> r.toProduct() }.awaitOneOrNull()
            ?.let { complete(listOf(it)).single() }

    override suspend fun slugTaken(organizationId: UUID, slug: String): Boolean =
        db.sql("SELECT EXISTS (SELECT 1 FROM catalog_product WHERE org_id = :org AND slug = :s) AS taken").bind("org", organizationId).bind("s", slug)
            .map { r, _ -> r.get("taken", Boolean::class.javaObjectType)!! }.awaitOne()

    override suspend fun list(organizationId: UUID, filter: ProductFilter, limit: Int, offset: Long): List<Product> {
        val binds = mutableMapOf<String, Any>()
        val where = buildString {
            append("p.org_id = :org")
            filter.status?.let { append(" AND p.status = :st"); binds["st"] = it.name }
            filter.text?.let { append(" AND p.search_text LIKE :q"); binds["q"] = "%" + it.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%" }
            filter.ids?.let { append(" AND p.id = ANY(:ids)"); binds["ids"] = it.toTypedArray() }
            filter.categoryIds?.let { append(" AND EXISTS (SELECT 1 FROM catalog_product_category c WHERE c.product_id = p.id AND c.category_id = ANY(:cats))"); binds["cats"] = it.toTypedArray() }
            if (filter.onSaleOnly) append(" AND x.price IS NOT NULL")
        }
        val order = when (filter.sort) {
            ProductSort.NEWEST -> "p.created_at DESC"; ProductSort.NAME -> "lower(p.name)"; ProductSort.PRICE_ASC -> "x.price"; ProductSort.PRICE_DESC -> "x.price DESC"
        }
        val rows = binds.entries.fold(
            db.sql(
                "SELECT $COLUMNS FROM catalog_product p LEFT JOIN LATERAL (SELECT min(v.price_cents) AS price FROM catalog_variant v WHERE v.product_id = p.id AND v.active) x ON true " +
                    "WHERE $where ORDER BY $order, p.id LIMIT :limit OFFSET :offset",
            ).bind("org", organizationId).bind("limit", limit).bind("offset", offset),
        ) { spec, (k, v) -> spec.bind(k, v) }.map { r, _ -> r.toProduct() }.flow().toList()
        return complete(rows)
    }

    override suspend fun countInPlan(organizationId: UUID): Long =
        db.sql("SELECT count(*) AS n FROM catalog_product WHERE org_id = :org AND status <> 'ARCHIVED'").bind("org", organizationId).map { r, _ -> r.long("n")!! }.awaitOne()

    /** Variantes y categorías de varios productos con dos consultas en total. */
    private suspend fun complete(products: List<Product>): List<Product> {
        if (products.isEmpty()) return products
        val ids = products.map { it.id }.toTypedArray()
        val variants = db.sql("SELECT product_id, sku, price_cents, compare_at_cents, option_values, image_url, active FROM catalog_variant WHERE product_id = ANY(:ids) ORDER BY product_id, position")
            .bind("ids", ids).map { r, _ -> r.get("product_id", UUID::class.java)!! to r.toVariant() }.flow().toList().groupBy({ it.first }, { it.second })
        val categories = db.sql("SELECT product_id, category_id FROM catalog_product_category WHERE product_id = ANY(:ids) ORDER BY category_id")
            .bind("ids", ids).map { r, _ -> r.get("product_id", UUID::class.java)!! to r.get("category_id", UUID::class.java)!! }.flow().toList().groupBy({ it.first }, { it.second })
        return products.map { it.copy(variants = variants[it.id].orEmpty(), categoryIds = categories[it.id].orEmpty()) }
    }

    private fun Readable.text(name: String): String? = get(name, String::class.java)

    @Suppress("UNCHECKED_CAST")
    private fun Readable.toVariant() = Variant(
        text("sku")!!, Cents(long("price_cents")!!), long("compare_at_cents")?.let(::Cents), (get("option_values", Array<String>::class.java) as Array<String>).toList(),
        text("image_url"), get("active", Boolean::class.javaObjectType)!!,
    )

    private fun Readable.toProduct() = Product(
        get("id", UUID::class.java)!!, get("org_id", UUID::class.java)!!, text("slug")!!, text("name")!!, text("description")!!, text("brand"), ProductStatus.valueOf(text("status")!!),
        Currency(text("currency")!!.trim()),
        Json.parseToJsonElement(text("options_json")!!).jsonArray.map { o -> ProductOption(o.jsonObject.string("name")!!, o.jsonObject["values"]!!.jsonArray.map { it.jsonPrimitive.content }) },
        emptyList(), Json.parseToJsonElement(text("images_json")!!).jsonArray.map { ProductImage(it.jsonObject.string("url")!!, it.jsonObject.string("alt")) },
        emptyList(), text("seo_title"), text("seo_description"), instant("created_at")!!, instant("updated_at")!!, get("vat_percent", Int::class.javaObjectType),
    )

    private fun JsonObject.string(key: String): String? = get(key)?.jsonPrimitive?.contentOrNull
    private fun optionsJson(l: List<ProductOption>) = JsonArray(l.map { JsonObject(mapOf("name" to JsonPrimitive(it.name), "values" to JsonArray(it.values.map(::JsonPrimitive)))) }).toString()
    private fun imagesJson(l: List<ProductImage>) = JsonArray(l.map { JsonObject(mapOf("url" to JsonPrimitive(it.url), "alt" to JsonPrimitive(it.alt))) }).toString()

    private companion object {
        const val COLUMNS = "p.id, p.org_id, p.slug, p.name, p.description, p.brand, p.status, p.currency, p.options::text AS options_json, p.images::text AS images_json, " +
            "p.seo_title, p.seo_description, p.created_at, p.updated_at, p.vat_percent"
    }
}
