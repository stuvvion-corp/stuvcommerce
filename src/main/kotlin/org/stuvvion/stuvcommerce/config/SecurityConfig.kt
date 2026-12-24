package org.stuvvion.stuvcommerce.config

import java.util.UUID
import kotlinx.coroutines.reactor.mono
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.ReactiveAuthenticationManager
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity
import org.springframework.security.config.web.server.SecurityWebFiltersOrder
import org.springframework.security.config.web.server.ServerHttpSecurity
import org.springframework.security.core.Authentication
import org.springframework.security.core.userdetails.MapReactiveUserDetailsService
import org.springframework.security.core.userdetails.User
import org.springframework.security.authentication.UserDetailsRepositoryReactiveAuthenticationManager
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2Error
import org.springframework.security.oauth2.core.OAuth2TokenValidator
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtValidators
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder
import org.springframework.security.web.server.SecurityWebFilterChain
import org.springframework.security.web.server.authentication.AuthenticationWebFilter
import org.springframework.security.web.server.authentication.HttpStatusServerEntryPoint
import org.springframework.security.web.server.authentication.ServerAuthenticationEntryPointFailureHandler
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.reactive.CorsConfigurationSource
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource
import org.stuvvion.stuvcommerce.shared.adapter.input.web.REQUEST_ID_HEADER
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.CUSTOMER_TOKEN_HEADER
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.StoreKeyAuthentication
import org.stuvvion.stuvcommerce.storefront.api.StoreKeyDirectory
import reactor.core.publisher.Mono

/**
 * Tres cadenas independientes:
 *  - rutas /store → clave de tienda `X-Store-Key` (CORS por orígenes configurados).
 *  - rutas /api   → JWT de cliente emitido por Management; se valida con su JWKS (sin secreto compartido).
 *  - resto       → solo /actuator/health, /actuator/prometheus (basic) y los avisos firmados de Nuvei; todo lo demás denegado.
 */
@Configuration
@EnableWebFluxSecurity
class SecurityConfig {

    @Bean @Order(0)
    fun metricsChain(
        http: ServerHttpSecurity,
        @Value("\${stuvcommerce.metrics.username:prometheus}") username: String,
        @Value("\${stuvcommerce.metrics.password:}") password: String,
    ): SecurityWebFilterChain {
        val encoder = BCryptPasswordEncoder()
        val users = MapReactiveUserDetailsService(User.withUsername(username).password(encoder.encode(password.ifBlank { UUID.randomUUID().toString() })).roles("METRICS").build())
        val manager = UserDetailsRepositoryReactiveAuthenticationManager(users).apply { setPasswordEncoder(encoder) }
        return http.securityMatcher(ServerWebExchangeMatchers.pathMatchers("/actuator/prometheus"))
            .csrf { it.disable() }.formLogin { it.disable() }.logout { it.disable() }
            .authenticationManager(manager).httpBasic { }
            .authorizeExchange { it.anyExchange().hasRole("METRICS") }.build()
    }

    @Bean @Order(1)
    fun storefrontChain(http: ServerHttpSecurity, directory: StoreKeyDirectory, @Value("\${stuvcommerce.cors.allowed-origins:}") origins: List<String>): SecurityWebFilterChain {
        val manager = ReactiveAuthenticationManager { auth ->
            mono<Authentication> {
                val key = (auth as StoreKeyAuthentication).rawKey ?: throw BadCredentialsException("missing store key")
                val resolved = directory.resolve(key) ?: throw BadCredentialsException("invalid store key")
                StoreKeyAuthentication(resolved.organizationId, null, resolved.storeId)
            }
        }
        val filter = AuthenticationWebFilter(manager).apply {
            setServerAuthenticationConverter { ex ->
                Mono.justOrEmpty(ex.request.headers.getFirst("X-Store-Key")).map<Authentication> { StoreKeyAuthentication(UUID(0, 0), it) }
            }
            setAuthenticationFailureHandler(ServerAuthenticationEntryPointFailureHandler(HttpStatusServerEntryPoint(HttpStatus.UNAUTHORIZED)))
        }
        val cors = CorsConfiguration().apply {
            allowedOrigins = origins.filter { it.isNotBlank() }
            allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            allowedHeaders = listOf("X-Store-Key", CUSTOMER_TOKEN_HEADER, "Idempotency-Key", "Content-Type")
            exposedHeaders = listOf(REQUEST_ID_HEADER)
            maxAge = 600
        }
        val source: CorsConfigurationSource = UrlBasedCorsConfigurationSource().apply { registerCorsConfiguration("/store/**", cors) }
        return http.securityMatcher(ServerWebExchangeMatchers.pathMatchers("/store/**"))
            .csrf { it.disable() }.formLogin { it.disable() }.httpBasic { it.disable() }.logout { it.disable() }
            .cors { it.configurationSource(source) }
            .addFilterAt(filter, SecurityWebFiltersOrder.AUTHENTICATION)
            .authorizeExchange { it.pathMatchers(HttpMethod.OPTIONS).permitAll().anyExchange().authenticated() }
            .exceptionHandling { it.authenticationEntryPoint(HttpStatusServerEntryPoint(HttpStatus.UNAUTHORIZED)) }
            .build()
    }

    @Bean @Order(2)
    fun adminChain(http: ServerHttpSecurity, decoder: ReactiveJwtDecoder, @Value("\${stuvcommerce.cors.allowed-origins:}") origins: List<String>): SecurityWebFilterChain {
        // Misma lista de orígenes que /store, para la web del comerciante (stuvcommerceapp Wasm) si se sirve desde otro origen. Sin cookies: solo Bearer.
        val cors = CorsConfiguration().apply {
            allowedOrigins = origins.filter { it.isNotBlank() }
            allowedMethods = listOf("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")
            allowedHeaders = listOf("Authorization", "Content-Type", "Idempotency-Key")
            exposedHeaders = listOf(REQUEST_ID_HEADER)
            maxAge = 600
        }
        val source: CorsConfigurationSource = UrlBasedCorsConfigurationSource().apply { registerCorsConfiguration("/api/**", cors) }
        return http.securityMatcher(ServerWebExchangeMatchers.pathMatchers("/api/**"))
            .csrf { it.disable() }.formLogin { it.disable() }.httpBasic { it.disable() }.logout { it.disable() }
            .cors { it.configurationSource(source) }
            .oauth2ResourceServer { rs -> rs.jwt { it.jwtDecoder(decoder) } }
            .authorizeExchange { it.pathMatchers(HttpMethod.OPTIONS).permitAll().anyExchange().authenticated() }.build()
    }

    /**
     * El contrato OpenAPI y Swagger UI solo existen si `API_DOCS_ENABLED=true` (springdoc responde 404 si no); aquí solo se deja de
     * bloquearlos para que esa opción funcione en desarrollo y staging. En producción sigue desactivado por defecto.
     */
    @Bean @Order(3)
    fun defaultChain(http: ServerHttpSecurity): SecurityWebFilterChain =
        http.csrf { it.disable() }.formLogin { it.disable() }.httpBasic { it.disable() }.logout { it.disable() }
            .authorizeExchange {
                it.pathMatchers("/actuator/health", "/actuator/health/**").permitAll()
                    .pathMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**", "/webjars/**").permitAll()
                    .pathMatchers(HttpMethod.GET, "/media/*/*").permitAll() // fotos de las tiendas
                    .pathMatchers(HttpMethod.POST, "/webhooks/nuvei/*").permitAll() // la autenticidad la da la firma del aviso
                    .anyExchange().denyAll()
            }.build()

    /** Valida firma (JWKS de Management), caducidad e issuer; exige `org_id` UUID y `role`. No acepta tokens de administradores ni de cuentas de servicio (issuer distinto). */
    @Bean
    fun tenantJwtDecoder(@Value("\${stuvcommerce.security.jwks-uri}") jwksUri: String, @Value("\${stuvcommerce.security.tenant-issuer:stuvvion-management-tenant}") issuer: String): ReactiveJwtDecoder {
        val decoder = NimbusReactiveJwtDecoder.withJwkSetUri(jwksUri).build()
        val claims = OAuth2TokenValidator<Jwt> { jwt ->
            val org = jwt.getClaimAsString("org_id")
            val ok = org != null && runCatching { UUID.fromString(org) }.isSuccess && !jwt.getClaimAsString("role").isNullOrBlank()
            if (ok) OAuth2TokenValidatorResult.success() else OAuth2TokenValidatorResult.failure(OAuth2Error("invalid_token", "missing organization or role", null))
        }
        decoder.setJwtValidator(DelegatingOAuth2TokenValidator(JwtValidators.createDefaultWithIssuer(issuer), claims))
        return decoder
    }
}
