package org.stuvvion.stuvcommerce

import java.io.File
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext
import org.springframework.test.web.reactive.server.WebTestClient
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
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
        for (path in listOf("/api/v1/admin/stores", "/api/v1/admin/stores/{id}", "/store/v1/store", "/api/v1/admin/products", "/store/v1/checkouts")) {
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

    companion object {
        private val pg = TestDatabase.start("postgres:17-alpine")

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
