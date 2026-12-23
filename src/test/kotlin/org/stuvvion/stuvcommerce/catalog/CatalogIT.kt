package org.stuvvion.stuvcommerce.catalog

import java.sql.DriverManager
import java.time.Duration
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.runBlocking
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Tag
import org.springframework.r2dbc.connection.R2dbcTransactionManager
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.transaction.reactive.TransactionalOperator
import org.stuvvion.stuvcommerce.catalog.adapter.output.persistence.R2dbcCategoryRepository
import org.stuvvion.stuvcommerce.catalog.adapter.output.persistence.R2dbcProductRepository
import org.stuvvion.stuvcommerce.catalog.application.port.input.CategoryInput
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductInput
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductSearch
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductSort
import org.stuvvion.stuvcommerce.catalog.application.port.input.StoreSearch
import org.stuvvion.stuvcommerce.catalog.application.port.input.VariantInput
import org.stuvvion.stuvcommerce.catalog.application.service.CatalogService
import org.stuvvion.stuvcommerce.catalog.application.service.CategoryService
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductImage
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductOption
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductStatus
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.inventory.adapter.output.persistence.R2dbcStockRepository
import org.stuvvion.stuvcommerce.inventory.application.service.InventoryService
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.R2dbcTransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.support.MutableClock
import org.stuvvion.stuvcommerce.support.TestDatabase

@Tag("integration")
class CatalogIT {
    private val clock = MutableClock()
    private val tx = R2dbcTransactionRunner(TransactionalOperator.create(R2dbcTransactionManager(dbh.connectionFactory)))
    private var limit: Long? = null
    private val gate = object : EntitlementsGate { override suspend fun forOrganization(organizationId: UUID) = OrgEntitlements(true, limit, null) }
    private val inventory = InventoryService(R2dbcStockRepository(db), tx, clock)
    private val catalog = CatalogService(R2dbcProductRepository(db), R2dbcCategoryRepository(db), inventory, gate, tx, clock)
    private val categories = CategoryService(R2dbcCategoryRepository(db))
    private val org = UUID.randomUUID()

    private fun simple(name: String, sku: String, price: Long, status: ProductStatus = ProductStatus.ACTIVE, inCategories: List<UUID> = emptyList()) =
        ProductInput(name, "USD", listOf(VariantInput(sku, price)), status = status, categoryIds = inCategories)
    private val shirt = ProductInput(
        "Camiseta Básica", "usd",
        listOf(
            VariantInput("cam-s-rojo", 1500, 2000, listOf("S", "Rojo")),
            VariantInput("cam-m-rojo", 1800, null, listOf("M", "Rojo"), "https://cdn.example.com/m.jpg"),
            VariantInput("cam-m-azul", 1800, null, listOf("M", "Azul"), active = false),
        ),
        description = "Algodón **peinado**", brand = "Andina", status = ProductStatus.ACTIVE,
        options = listOf(ProductOption("Talla", listOf("S", "M")), ProductOption("Color", listOf("Rojo", "Azul"))), images = listOf(ProductImage("https://cdn.example.com/a.jpg", "Frente")),
    )

    @Test fun `a product with variants is saved, read back and sold by sku`() = runBlocking<Unit> {
        val p = catalog.create(org, shirt)
        assertEquals(p, catalog.get(org, p.id))
        assertEquals("camiseta-basica", p.slug)
        inventory.setOnHand(org, "CAM-M-ROJO", 3)
        val shown = catalog.product(org, "camiseta-basica")
        assertEquals(mapOf("CAM-S-ROJO" to 0L, "CAM-M-ROJO" to 3L), shown.available)       // la variante oculta no se ve
        val sellable = catalog.sellable(org, "CAM-M-ROJO")!!
        assertEquals(listOf("Camiseta Básica · M / Rojo", 1800L, "https://cdn.example.com/m.jpg"), listOf(sellable.name, sellable.unitCents, sellable.imageUrl))
        assertEquals("https://cdn.example.com/a.jpg", catalog.sellable(org, "CAM-S-ROJO")!!.imageUrl)
        assertEquals(null, catalog.sellable(org, "CAM-M-AZUL"))
        assertEquals(null, catalog.sellable(UUID.randomUUID(), "CAM-M-ROJO"))
        assertFailsWith<NotFoundException> { catalog.get(UUID.randomUUID(), p.id) }
        catalog.setStatus(org, p.id, ProductStatus.DRAFT)
        assertFailsWith<NotFoundException> { catalog.product(org, "camiseta-basica") }
        assertEquals(null, catalog.sellable(org, "CAM-M-ROJO"))
    }

    @Test fun `replacing keeps the slug, drops missing variants and never takes the sku of another product`() = runBlocking<Unit> {
        val p = catalog.create(org, shirt)
        catalog.create(org, simple("Taza", "TAZA", 900))
        val next = catalog.replace(org, p.id, shirt.copy(name = "Camiseta Premium", variants = shirt.variants.take(1)))
        assertEquals("camiseta-basica" to listOf("CAM-S-ROJO"), next.slug to catalog.get(org, p.id).variants.map { it.sku })
        assertFailsWith<ConflictException> { catalog.replace(org, p.id, simple("Camiseta", "TAZA", 1)) }
        assertEquals("Camiseta Premium", catalog.get(org, p.id).name)                          // no quedó a medias
        assertEquals(900, catalog.sellable(org, "TAZA")!!.unitCents)
        assertFailsWith<ConflictException> { catalog.create(org, simple("Otra", "OTRA", 1).copy(slug = "taza")) }
        assertEquals("taza-2", catalog.create(org, simple("Taza", "TAZA-2", 1)).slug)
    }

    @Test fun `invalid products are refused`() = runBlocking<Unit> {
        fun bad(input: ProductInput) = assertFailsWith<InvalidInputException>(input.toString()) { runBlocking { catalog.create(org, input) } }
        bad(shirt.copy(variants = emptyList()))
        bad(shirt.copy(variants = listOf(VariantInput("A", 1, null, listOf("S")))))                              // falta el color
        bad(shirt.copy(variants = listOf(VariantInput("A", 1, null, listOf("XL", "Rojo")))))                    // valor inexistente
        bad(shirt.copy(variants = listOf(VariantInput("A", 1, null, listOf("S", "Rojo")), VariantInput("B", 1, null, listOf("S", "Rojo")))))
        bad(simple("X", "A", 100).copy(variants = listOf(VariantInput("A", 100, 100))))
        bad(simple("X", "A", -1)); bad(simple("X", "con espacio", 1)); bad(simple(" ", "A", 1)); bad(simple("X", "A", 1).copy(currency = "dólar"))
        bad(simple("X", "A", 1).copy(images = listOf(ProductImage("http://example.com/a.jpg", null))))
        bad(simple("X", "A", 1, inCategories = listOf(UUID.randomUUID())))
    }

    @Test fun `shoppers filter by category with its subcategories, search without accents and sort by price`() = runBlocking<Unit> {
        val drinks = categories.create(org, CategoryInput("Bebidas"))
        val coffee = categories.create(org, CategoryInput("Café", parentId = drinks.id))
        catalog.create(org, simple("Café de Loja", "LOJA", 1200, inCategories = listOf(coffee.id))); clock.advance(Duration.ofMinutes(1))
        catalog.create(org, simple("Té verde", "TE", 500, inCategories = listOf(drinks.id))); clock.advance(Duration.ofMinutes(1))
        catalog.create(org, simple("Taza 100%", "TAZA", 800)); catalog.create(org, simple("Oculto", "OC", 1, ProductStatus.DRAFT, listOf(drinks.id)))
        suspend fun names(s: StoreSearch) = catalog.products(org, s).items.map { it.product.name }
        assertEquals(listOf("Taza 100%", "Té verde", "Café de Loja"), names(StoreSearch()))
        assertEquals(listOf("Té verde", "Café de Loja"), names(StoreSearch(categorySlug = "bebidas")))
        assertEquals(listOf("Café de Loja"), names(StoreSearch(categorySlug = "cafe")))
        assertEquals(listOf("Café de Loja"), names(StoreSearch(text = " CAFE ")))
        assertEquals(listOf("Taza 100%"), names(StoreSearch(text = "0%")))
        assertEquals(emptyList(), names(StoreSearch(text = "t_za")))
        assertEquals(listOf("Té verde", "Taza 100%", "Café de Loja"), names(StoreSearch(sort = ProductSort.PRICE_ASC)))
        assertFailsWith<NotFoundException> { names(StoreSearch(categorySlug = "nada")) }
        val first = catalog.products(org, StoreSearch(limit = 2))
        assertEquals(2 to 2, first.items.size to first.nextPage)
        assertEquals(1 to null, catalog.products(org, StoreSearch(limit = 2, page = 2)).let { it.items.size to it.nextPage })
        val ids = catalog.search(org, ProductSearch()).items.associate { it.name to it.id }
        assertEquals(listOf("Café de Loja", "Taza 100%"), names(StoreSearch(ids = listOf(ids.getValue("Café de Loja"), ids.getValue("Oculto"), ids.getValue("Taza 100%")))))
        assertEquals(listOf("Oculto"), catalog.search(org, ProductSearch(status = ProductStatus.DRAFT)).items.map { it.name })
    }

    @Test fun `categories cannot loop, nest too deep or disappear with children`() = runBlocking<Unit> {
        val chain = generateSequence(1) { it + 1 }.take(5).fold(emptyList<UUID>()) { l, n -> l + runBlocking { categories.create(org, CategoryInput("Nivel $n", parentId = l.lastOrNull())).id } }
        assertFailsWith<InvalidInputException> { categories.create(org, CategoryInput("Nivel 6", parentId = chain.last())) }
        assertFailsWith<InvalidInputException> { categories.update(org, chain[0], CategoryInput("Nivel 1", parentId = chain[2])) }
        assertFailsWith<ConflictException> { categories.delete(org, chain[3]) }
        assertFailsWith<ConflictException> { categories.create(org, CategoryInput("nivel 1")) }
        assertFailsWith<InvalidInputException> { categories.create(UUID.randomUUID(), CategoryInput("Ajena", parentId = chain[0])) }
        val p = catalog.create(org, simple("Café", "CAFE", 1, inCategories = listOf(chain.last())))
        categories.delete(org, chain.last())
        assertEquals(emptyList(), catalog.get(org, p.id).categoryIds)
    }

    @Test fun `archived products leave room in the plan`() = runBlocking<Unit> {
        limit = 1
        val p = catalog.create(org, simple("Uno", "UNO", 1))
        assertFailsWith<EntitlementException> { catalog.create(org, simple("Dos", "DOS", 1)) }
        catalog.setStatus(org, p.id, ProductStatus.ARCHIVED)
        catalog.create(org, simple("Dos", "DOS", 1))
        assertFailsWith<EntitlementException> { catalog.setStatus(org, p.id, ProductStatus.ACTIVE) }
    }

    /** Datos de la versión publicada: cada producto pasa a tener una variante con su SKU y su precio, y lo ya vendido no cambia. */
    @Test fun `products and orders from the previous version survive the migration`() = runBlocking<Unit> {
        val old = TestDatabase.start("postgres:17-alpine")
        fun flyway(target: String) = Flyway.configure().dataSource(old.jdbcUrl, old.user, old.password).target(target).load().migrate()
        flyway("4")
        val saga = UUID.randomUUID()
        DriverManager.getConnection(old.jdbcUrl, old.user, old.password).use { c ->
            c.createStatement().execute(
                """
                INSERT INTO catalog_product (id, org_id, sku, name, price_cents, currency, active, created_at) VALUES
                    (gen_random_uuid(), '$org', 'CAFÉ.1', 'Café Loja', 1200, 'USD', true, now()), (gen_random_uuid(), '$org', 'A.1', 'Uno', 1, 'USD', true, now()),
                    (gen_random_uuid(), '$org', 'A-1', 'Dos', 2, 'USD', false, now()), (gen_random_uuid(), '${UUID.randomUUID()}', 'A-1', 'De otro', 3, 'USD', true, now());
                INSERT INTO orders_order (id, org_id, ref, status, customer_email, currency, total_cents, created_at, updated_at) VALUES (gen_random_uuid(), '$org', '$saga', 'CONFIRMED', 'a@b.co', 'USD', 2400, now(), now());
                INSERT INTO saga_instance (id, org_id, idempotency_key, status, next_attempt_at, customer_email, currency, ship_recipient, ship_line1, ship_city, ship_postal_code, ship_country, created_at, updated_at)
                    VALUES ('$saga', '$org', 'key-0001', 'RUNNING', now(), 'a@b.co', 'USD', 'A', 'B', 'C', 'D', 'EC', now(), now());
                INSERT INTO saga_line (saga_id, sku, quantity) VALUES ('$saga', 'A.1', 2), ('$saga', 'BORRADO', 1);
                """.trimIndent(),
            )
        }
        flyway("latest")
        val repo = R2dbcProductRepository(DatabaseClient.create(old.connectionFactory))
        assertEquals("Café Loja" to 1200L, repo.findBySku(org, "CAFÉ.1")!!.let { it.product.name to it.variant.price.value })
        assertEquals(ProductStatus.DRAFT, repo.findBySku(org, "A-1")!!.product.status)
        assertEquals(2, setOf("A.1", "A-1").map { repo.findBySku(org, it)!!.product.slug }.toSet().size)
        DriverManager.getConnection(old.jdbcUrl, old.user, old.password).use { c ->
            val rs = c.createStatement().executeQuery("SELECT string_agg(sku || '|' || name || '|' || unit_cents, ',' ORDER BY sku) FROM saga_line"); rs.next()
            assertEquals("A.1|Uno|1,BORRADO|BORRADO|0", rs.getString(1))
        }
    }

    companion object {
        private val dbh = TestDatabase.start("postgres:17-alpine").migrate()
        private val db = DatabaseClient.create(dbh.connectionFactory)
    }
}
