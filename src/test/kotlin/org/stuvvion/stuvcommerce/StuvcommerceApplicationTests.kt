package org.stuvvion.stuvcommerce

import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.testcontainers.postgresql.PostgreSQLContainer
import org.testcontainers.utility.DockerImageName

/**
 * Requiere Docker: ./gradlew integrationTest. Arranca el contexto completo contra PostgreSQL REAL (misma versión que producción):
 * cableado de beans, resolución de propiedades y migraciones Flyway (incluido el callback de permisos).
 * Management no se contacta al arrancar, así que basta con URLs sintácticamente válidas.
 */
@Tag("integration")
@SpringBootTest
class StuvcommerceApplicationTests {

    @Test
    fun contextLoads() {
    }

    companion object {
        private val pg = PostgreSQLContainer(DockerImageName.parse("postgres:17-alpine")).apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun properties(registry: DynamicPropertyRegistry) {
            registry.add("DB_HOST") { pg.host }
            registry.add("DB_PORT") { pg.firstMappedPort }
            registry.add("DB_NAME") { pg.databaseName }
            registry.add("DB_USER") { pg.username }
            registry.add("DB_PASSWORD") { pg.password }
            registry.add("MANAGEMENT_API_URL") { "http://management.invalid" }
            registry.add("MANAGEMENT_TOKEN_URL") { "http://management.invalid/api/v1/oauth/token" }
            registry.add("MANAGEMENT_JWKS_URI") { "http://management.invalid/.well-known/jwks.json" }
            registry.add("MANAGEMENT_CLIENT_SECRET") { "test" }
        }
    }
}
