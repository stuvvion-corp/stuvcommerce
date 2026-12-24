package org.stuvvion.stuvcommerce

import java.io.File
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers
import org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.stuvvion.stuvcommerce.observability.application.service.RequestLogBuffer
import org.stuvvion.stuvcommerce.storefront.application.service.StoreKeyService
import org.stuvvion.stuvcommerce.support.TestDatabase

/**
 * ./gradlew integrationTest (Docker, o IT_JDBC_URL: ver TestDatabase). Arranca el contexto completo contra PostgreSQL REAL (misma versión que producción):
 * cableado de beans, resolución de propiedades y migraciones Flyway (incluido el callback de permisos).
 * Management no se contacta al arrancar, así que basta con URLs sintácticamente válidas.
 */
@Tag("integration")
@SpringBootTest
class StuvcommerceApplicationTests {
    @Autowired lateinit var context: ApplicationContext

    @Test
    fun contextLoads() {
    }

    /** Contrato OpenAPI generado del código real: se exporta a build/openapi/stuvcommerce.json y se comprueba que expone las rutas públicas. */
    @Test
    fun `openapi contract is published and covers admin and storefront routes`() {
        val client = WebTestClient.bindToApplicationContext(context).build()   // incluye la cadena de seguridad real
        val json = client.get().uri("/v3/api-docs").exchange().expectStatus().isOk.expectBody(String::class.java).returnResult().responseBody!!
        File("build/openapi").mkdirs(); File("build/openapi/stuvcommerce.json").writeText(json)
        for (path in listOf("/api/v1/admin/stores", "/api/v1/admin/stores/{id}", "/store/v1/store", "/api/v1/admin/products", "/store/v1/checkouts",
            "/store/v1/carts/{cartId}/checkout", "/store/v1/customers", "/api/v1/admin/customers", "/api/v1/admin/payments/nuvei", "/api/v1/admin/observability/overview", "/webhooks/nuvei/{organizationId}", "/store/v1/products/{slug}", "/store/v1/categories", "/store/v1/carts/{cartId}/quote",
            "/api/v1/admin/categories", "/api/v1/admin/shipping-rates", "/api/v1/admin/discounts", "/api/v1/admin/orders/{id}/shipment", "/api/v1/admin/orders/{id}/refund", "/api/v1/admin/mail-settings", "/api/v1/admin/photos")) {
            assertTrue(json.contains("\"$path\""), "OpenAPI is missing $path")
        }
    }

    /** La web del comerciante (otro origen) necesita el preflight de la API admin sin token; un origen no listado no lo recibe. */
    @Test
    fun `admin api answers CORS preflight only for configured origins`() {
        val client = WebTestClient.bindToApplicationContext(context).configureClient().baseUrl("http://localhost").build()
        client.options().uri("/api/v1/admin/stores")
            .header("Origin", "https://app.example.com").header("Access-Control-Request-Method", "POST")
            .header("Access-Control-Request-Headers", "authorization,content-type")
            .exchange().expectStatus().isOk.expectHeader().valueEquals("Access-Control-Allow-Origin", "https://app.example.com")
        client.options().uri("/api/v1/admin/stores")
            .header("Origin", "https://evil.example.com").header("Access-Control-Request-Method", "POST")
            .exchange().expectStatus().isForbidden
    }

    /** Las fotos se ven sin sesión; subirlas la exige, y sin bucket configurado responde 503. */
    @Test
    fun `photos are public to read and owner only to upload`() {
        val client = WebTestClient.bindToApplicationContext(context).apply(SecurityMockServerConfigurers.springSecurity()).configureClient().build()
        val photo = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0)
        client.post().uri("/api/v1/admin/photos").header("Content-Type", "image/jpeg").bodyValue(photo).exchange().expectStatus().isUnauthorized
        client.get().uri("/media/${UUID.randomUUID()}/${UUID.randomUUID()}.jpg").exchange().expectStatus().isNotFound
        client.mutateWith(mockJwt().jwt { it.claim("org_id", UUID.randomUUID().toString()).claim("role", "OWNER") })
            .post().uri("/api/v1/admin/photos").header("Content-Type", "image/jpeg").bodyValue(photo).exchange().expectStatus().isEqualTo(503)
    }

    /** La API de la tienda por HTTP con la seguridad real: clave de tienda, sesión del comprador y errores. */
    @Test
    fun `a shopper opens a cart and an account over http`() {
        val org = UUID.randomUUID()
        val key = runBlocking { context.getBean(StoreKeyService::class.java).create(org, "web").rawKey }
        val client = WebTestClient.bindToApplicationContext(context).build().mutate().defaultHeader("Content-Type", "application/json").build()
        client.post().uri("/store/v1/carts").exchange().expectStatus().isUnauthorized
        fun shop() = client.mutate().defaultHeader("X-Store-Key", key).build()
        shop().post().uri("/store/v1/carts").exchange().expectStatus().isBadRequest     // clave de organización: hace falta la moneda
        shop().post().uri("/store/v1/carts").bodyValue("""{"currency":"USD"}""").exchange().expectStatus().isCreated
            .expectBody().jsonPath("$.status").isEqualTo("OPEN").jsonPath("$.readyForCheckout").isEqualTo(false)
        shop().get().uri("/store/v1/customers/me").exchange().expectStatus().isUnauthorized.expectBody().jsonPath("$.code").isEqualTo("unauthenticated")
        val body = shop().post().uri("/store/v1/customers").bodyValue("""{"email":"ana@example.com","name":"Ana","password":"una-clave-larga"}""")
            .exchange().expectStatus().isCreated.expectBody(String::class.java).returnResult().responseBody!!
        assertFalse(body.contains("una-clave-larga") || body.contains("$2a$"))
        val token = Regex("\"token\":\"(scs_[^\"]+)\"").find(body)!!.groupValues[1]
        shop().get().uri("/store/v1/customers/me").header("X-Customer-Token", token).exchange().expectStatus().isOk.expectBody().jsonPath("$.email").isEqualTo("ana@example.com")
        shop().get().uri("/store/v1/customers/me/orders").header("X-Customer-Token", token).exchange().expectStatus().isOk
        shop().get().uri("/store/v1/payment-config").exchange().expectStatus().isOk.expectBody().jsonPath("$.provider").isEqualTo("sandbox")
    }

    /** Los avisos de la pasarela entran sin sesión, pero sin firma válida no hacen nada (203 es el código que espera Nuvei). */
    @Test
    fun `an unsigned payment notification is refused`() {
        val client = WebTestClient.bindToApplicationContext(context).build()
        client.post().uri("/webhooks/nuvei/${UUID.randomUUID()}").header("Content-Type", "application/json").bodyValue("{}").exchange().expectStatus().isEqualTo(203)
        client.get().uri("/webhooks/nuvei/${UUID.randomUUID()}").exchange().expectStatus().isUnauthorized
    }

    /** Panel y tienda quedan registrados con el patrón de la ruta y el código del error; solo el propietario los consulta. */
    @Test
    fun `requests are recorded per organization and shown to its owner`() {
        val org = UUID.randomUUID()
        val key = runBlocking { context.getBean(StoreKeyService::class.java).create(org, "web").rawKey }
        val client = WebTestClient.bindToApplicationContext(context).apply(SecurityMockServerConfigurers.springSecurity()).build()
        fun member(role: String, of: UUID = org) = client.mutateWith(mockJwt().jwt { it.claim("org_id", of.toString()).claim("role", role) })
        client.get().uri("/store/v1/carts/${UUID.randomUUID()}").header("X-Store-Key", key).exchange().expectStatus().isNotFound.expectHeader().exists("X-Request-Id")
        client.get().uri("/store/v1/no-existe").header("X-Store-Key", key).exchange().expectStatus().isNotFound.expectBody().jsonPath("$.code").isEqualTo("not_found")
        client.get().uri("/store/v1/products").exchange().expectStatus().isUnauthorized.expectHeader().doesNotExist("X-Request-Id")
        member("MEMBER").get().uri("/api/v1/admin/stores").exchange().expectStatus().isOk
        // El registro se anota al cerrar la petición, que puede ser un instante después de que el cliente reciba la respuesta.
        fun recorded() = DriverManager.getConnection(pg.jdbcUrl, pg.user, pg.password).use { c ->
            c.createStatement().executeQuery("SELECT count(*) FROM observability_request WHERE org_id = '$org'").let { it.next(); it.getInt(1) }
        }
        val deadline = System.nanoTime() + 5_000_000_000
        do { runBlocking { context.getBean(RequestLogBuffer::class.java).flush() } } while (recorded() < 3 && System.nanoTime() < deadline)

        member("OWNER").get().uri("/api/v1/admin/observability/requests?period=24h&limit=2").exchange().expectStatus().isOk.expectBody()
            .jsonPath("$.items.length()").isEqualTo(2).jsonPath("$.items[0].route").isEqualTo("/api/v1/admin/stores").jsonPath("$.nextBefore").isNotEmpty
        member("OWNER").get().uri("/api/v1/admin/observability/requests?status=4xx").exchange().expectStatus().isOk.expectBody()
            .jsonPath("$.items.length()").isEqualTo(2).jsonPath("$.items[0].route").isEqualTo("(no route)")
            .jsonPath("$.items[1].route").isEqualTo("/store/v1/carts/{id}").jsonPath("$.items[1].errorCode").isEqualTo("not_found")
        member("OWNER").get().uri("/api/v1/admin/observability/overview").exchange().expectStatus().isOk.expectBody()
            .jsonPath("$.api.requests").isEqualTo(3).jsonPath("$.api.errors4xx").isEqualTo(2).jsonPath("$.attention.paymentsReady").isEqualTo(true)
            .jsonPath("$.series.length()").isEqualTo(8).jsonPath("$.checkouts.total").isEqualTo(0)
        member("OWNER", UUID.randomUUID()).get().uri("/api/v1/admin/observability/requests").exchange().expectStatus().isOk.expectBody().jsonPath("$.items.length()").isEqualTo(0)
        member("MEMBER").get().uri("/api/v1/admin/observability/overview").exchange().expectStatus().isForbidden
        member("OWNER").get().uri("/api/v1/admin/observability/overview?period=1y").exchange().expectStatus().isBadRequest
    }

    /** Catálogo, envío y descuento por HTTP: lo que escribe el panel es lo que cotiza la tienda. */
    @Test
    fun `the merchant sets up the shop and a shopper gets a quote`() {
        val org = UUID.randomUUID(); val product = UUID.randomUUID()
        val key = runBlocking { context.getBean(StoreKeyService::class.java).create(org, "web").rawKey }
        val client = WebTestClient.bindToApplicationContext(context).apply(SecurityMockServerConfigurers.springSecurity()).build()
        fun admin(role: String = "OWNER") = client.mutateWith(mockJwt().jwt { it.claim("org_id", org.toString()).claim("role", role) }).mutate().defaultHeader("Content-Type", "application/json").build()
        val shop = client.mutate().defaultHeader("X-Store-Key", key).defaultHeader("Content-Type", "application/json").build()

        val rate = """{"name":"Servientrega","currency":"USD","priceCents":350,"countries":["EC"],"cities":["Quito"]}"""
        admin("MEMBER").post().uri("/api/v1/admin/shipping-rates").bodyValue(rate).exchange().expectStatus().isForbidden
        admin().post().uri("/api/v1/admin/shipping-rates").bodyValue(rate).exchange().expectStatus().isCreated.expectBody().jsonPath("$.cities[0]").isEqualTo("quito")
        admin().post().uri("/api/v1/admin/discounts").bodyValue("""{"code":"navidad","kind":"PERCENT","percent":10}""").exchange().expectStatus().isCreated.expectBody().jsonPath("$.code").isEqualTo("NAVIDAD")
        admin().post().uri("/api/v1/admin/discounts").bodyValue("""{"code":"x","kind":"REGALO"}""").exchange().expectStatus().isBadRequest
        admin().post().uri("/api/v1/admin/categories").bodyValue("""{"name":"Cafés"}""").exchange().expectStatus().isCreated.expectBody().jsonPath("$.slug").isEqualTo("cafes")
        // Management no responde en esta prueba: sin plan confirmado no se crean productos.
        admin().post().uri("/api/v1/admin/products").bodyValue("""{"name":"Café","currency":"USD","variants":[{"sku":"CAFE","priceCents":1000}]}""").exchange().expectStatus().isEqualTo(402)
        DriverManager.getConnection(pg.jdbcUrl, pg.user, pg.password).use {
            it.createStatement().execute(
                "INSERT INTO catalog_product (id, org_id, slug, name, status, currency, created_at, updated_at) VALUES ('$product', '$org', 'cafe', 'Café', 'ACTIVE', 'USD', now(), now());" +
                    "INSERT INTO catalog_variant (id, org_id, product_id, sku, price_cents, position) VALUES (gen_random_uuid(), '$org', '$product', 'CAFE', 1000, 0);" +
                    "INSERT INTO inventory_stock (org_id, sku, on_hand) VALUES ('$org', 'CAFE', 50)",
            )
        }
        admin("MEMBER").get().uri("/api/v1/admin/products?status=ACTIVE").exchange().expectStatus().isOk.expectBody().jsonPath("$.items[0].variants[0].sku").isEqualTo("CAFE")
        admin().patch().uri("/api/v1/admin/products/$product").bodyValue("""{"status":"ACTIVE"}""").exchange().expectStatus().isOk
        shop.get().uri("/store/v1/products?ids=$product&ids=${UUID.randomUUID()}").exchange().expectStatus().isOk.expectBody()
            .jsonPath("$.items.length()").isEqualTo(1).jsonPath("$.items[0].sku").isEqualTo("CAFE").jsonPath("$.items[0].available").isEqualTo(true)
        shop.get().uri("/store/v1/products?sort=PRICE_ASC&query=cafe").exchange().expectStatus().isOk.expectBody().jsonPath("$.items[0].priceCents").isEqualTo(1000)
        shop.get().uri("/store/v1/products/cafe").exchange().expectStatus().isOk.expectBody().jsonPath("$.variants[0].available").isEqualTo(10)   // no se publican las 50
        shop.get().uri("/store/v1/categories").exchange().expectStatus().isOk.expectBody().jsonPath("$[0].slug").isEqualTo("cafes")

        val opened = shop.post().uri("/store/v1/carts").bodyValue("""{"currency":"USD"}""").exchange().expectStatus().isCreated.expectBody(String::class.java).returnResult().responseBody!!
        val cart = Regex("\"id\":\"([0-9a-f-]+)\"").find(opened)!!.groupValues[1]
        shop.put().uri("/store/v1/carts/$cart/items/CAFE").bodyValue("""{"quantity":2}""").exchange().expectStatus().isOk.expectBody().jsonPath("$.lines[0].slug").isEqualTo("cafe")
        shop.post().uri("/store/v1/carts/$cart/quote").exchange().expectStatus().isOk.expectBody().jsonPath("$.shippingRequired").isEqualTo(true).jsonPath("$.totalCents").isEqualTo(2000)
        val quoted = shop.post().uri("/store/v1/carts/$cart/quote").bodyValue("""{"country":"EC","city":"QUITO","discountCode":"navidad"}""").exchange().expectStatus().isOk.expectBody(String::class.java).returnResult().responseBody!!
        val option = Regex("\"shippingOptions\":\\[\\{\"id\":\"([0-9a-f-]+)\"").find(quoted)!!.groupValues[1]
        shop.post().uri("/store/v1/carts/$cart/checkout").header("Idempotency-Key", "compra-http-1")
            .bodyValue("""{"customerEmail":"ana@example.com","address":{"recipient":"Ana","line1":"Calle 1","city":"Quito","postalCode":"170150","country":"EC"},"paymentToken":"tok_ok","expectedTotalCents":2150,"shippingRateId":"$option","discountCode":"navidad"}""")
            .exchange().expectStatus().isEqualTo(402)                                                                       // de nuevo, sin plan confirmado
    }

    /** El rol de la aplicación solo puede borrar donde hace falta. */
    @Test
    fun `the application role can delete only where it has to`() {
        DriverManager.getConnection(pg.jdbcUrl, pg.user, pg.password).use { c ->
            val rs = c.createStatement().executeQuery("SELECT relname FROM pg_class WHERE relnamespace = 'public'::regnamespace AND relkind = 'r' AND has_table_privilege('stuvcommerce_app', oid, 'DELETE') ORDER BY 1")
            assertEquals(listOf("cart_item", "catalog_category", "catalog_product_category", "catalog_variant", "customers_address", "customers_password_reset", "invoicing_buyer", "observability_request", "promotions_redemption"), buildList { while (rs.next()) add(rs.getString(1)) })
        }
    }

    companion object {
        private val pg = TestDatabase.start("postgres:17-alpine").also {
            DriverManager.getConnection(it.jdbcUrl, it.user, it.password).use { c ->
                c.createStatement().execute("DO $$ BEGIN IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'stuvcommerce_app') THEN CREATE ROLE stuvcommerce_app; END IF; END $$")
            }
        }

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("DB_HOST") { pg.host }
            registry.add("DB_PORT") { pg.port }
            registry.add("DB_NAME") { pg.database }
            registry.add("DB_USER") { pg.user }
            registry.add("DB_PASSWORD") { pg.password }
            registry.add("MANAGEMENT_API_URL") { "http://management.invalid" }
            registry.add("MANAGEMENT_TOKEN_URL") { "http://management.invalid/api/v1/oauth/token" }
            registry.add("MANAGEMENT_JWKS_URI") { "http://management.invalid/.well-known/jwks.json" }
            registry.add("MANAGEMENT_CLIENT_SECRET") { "test" }
            registry.add("API_DOCS_ENABLED") { "true" }
            registry.add("CORS_ALLOWED_ORIGINS") { "https://app.example.com" }
        }
    }
}
