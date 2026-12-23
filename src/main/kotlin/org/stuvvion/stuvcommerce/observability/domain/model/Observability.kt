package org.stuvvion.stuvcommerce.observability.domain.model

import java.time.Duration
import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.TimeBucket

enum class Period(val key: String, val length: Duration, val bucket: TimeBucket) {
    DAY("24h", Duration.ofDays(1), TimeBucket.HOUR),
    WEEK("7d", Duration.ofDays(7), TimeBucket.DAY),
    MONTH("30d", Duration.ofDays(30), TimeBucket.DAY);

    companion object {
        fun of(raw: String?): Period = if (raw.isNullOrBlank()) WEEK else entries.firstOrNull { it.key == raw }
            ?: throw InvalidInputException("period must be one of ${entries.joinToString { it.key }}")
    }
}

/** `4xx`, `5xx` o un código concreto. */
data class StatusRange(val from: Int, val to: Int) {
    companion object {
        fun of(raw: String?): StatusRange? {
            if (raw.isNullOrBlank()) return null
            if (raw.length == 3 && raw[0] in '1'..'5' && raw.endsWith("xx", ignoreCase = true)) return (raw[0].digitToInt() * 100).let { StatusRange(it, it + 99) }
            val code = raw.toIntOrNull()?.takeIf { it in 100..599 } ?: throw InvalidInputException("status must be an HTTP code or a class such as 5xx")
            return StatusRange(code, code)
        }
    }
}

/** Una petición ya terminada. Guarda el patrón de la ruta, no la ruta: esta puede llevar el id de un comprador o de su carrito. */
data class RequestLog(
    val organizationId: UUID, val requestId: UUID, val method: String, val route: String, val status: Int, val durationMs: Int,
    val errorCode: String?, val userAgent: String?, val createdAt: Instant,
)

data class RecordedRequest(val id: Long, val request: RequestLog)
data class RouteStats(val method: String, val route: String, val requests: Long, val errors: Long, val p95Ms: Long)
data class ApiHealth(val requests: Long, val errors4xx: Long, val errors5xx: Long, val p50Ms: Long, val p95Ms: Long, val routes: List<RouteStats>)
