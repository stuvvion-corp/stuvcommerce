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
            "/store/v1/carts/{cartId}/checkout", "/store/v1/customers", "/api/v1/admin/customers", "/api/v1/admin/payments/nuvei", "/api/v1/admin/observability/overview", "/webhooks/nuvei/{organizationId}")) {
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
        runBlocking { context.getBean(RequestLogBuffer::class.java).flush() }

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

    /** El rol de la aplicación solo puede borrar donde hace falta. */
    @Test
    fun `the application role can delete only where it has to`() {
        DriverManager.getConnection(pg.jdbcUrl, pg.user, pg.password).use { c ->
            val rs = c.createStatement().executeQuery("SELECT relname FROM pg_class WHERE relnamespace = 'public'::regnamespace AND relkind = 'r' AND has_table_privilege('stuvcommerce_app', oid, 'DELETE') ORDER BY 1")
            assertEquals(listOf("cart_item", "customers_address", "observability_request"), buildList { while (rs.next()) add(rs.getString(1)) })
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
