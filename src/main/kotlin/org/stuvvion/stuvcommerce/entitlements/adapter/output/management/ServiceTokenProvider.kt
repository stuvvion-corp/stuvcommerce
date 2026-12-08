package org.stuvvion.stuvcommerce.entitlements.adapter.output.management

import java.time.Clock
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.springframework.http.MediaType
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.reactive.function.BodyInserters
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.awaitBody

/** Token de cuenta de servicio (Management, client_credentials). Se cachea hasta poco antes de caducar. Nunca se registra. */
class ServiceTokenProvider(
    private val web: WebClient,
    private val tokenUrl: String,
    private val clientId: String,
    private val clientSecret: String,
    private val clock: Clock,
) {
    private data class Cached(val token: String, val expiresAt: Instant)
    @Volatile private var cached: Cached? = null
    private val lock = Mutex()

    suspend fun token(forceRefresh: Boolean = false): String {
        val now = clock.instant()
        cached?.takeIf { !forceRefresh && it.expiresAt.isAfter(now) }?.let { return it.token }
        return lock.withLock {
            val again = cached
            if (!forceRefresh && again != null && again.expiresAt.isAfter(clock.instant())) return again.token
            val form = LinkedMultiValueMap<String, String>().apply {
                add("grant_type", "client_credentials"); add("client_id", clientId); add("client_secret", clientSecret)
            }
            val resp = web.post().uri(tokenUrl).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(form)).retrieve().awaitBody<Map<String, Any?>>()
            val t = resp["access_token"] as? String ?: error("token endpoint returned no access_token")
            val ttl = (resp["expires_in"] as? Number)?.toLong() ?: 300L
            cached = Cached(t, clock.instant().plusSeconds((ttl - 30).coerceAtLeast(30)))
            t
        }
    }
}