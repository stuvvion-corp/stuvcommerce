package org.stuvvion.stuvcommerce.observability.adapter.input.web.filter

import java.time.Clock
import java.util.Optional
import java.util.UUID
import org.springframework.core.Ordered
import org.springframework.security.core.context.ReactiveSecurityContextHolder
import org.springframework.web.reactive.HandlerMapping
import org.springframework.web.server.ServerWebExchange
import org.springframework.web.server.WebFilter
import org.springframework.web.server.WebFilterChain
import org.springframework.web.util.pattern.PathPattern
import org.springframework.web.util.pattern.PathPatternParser
import org.stuvvion.stuvcommerce.observability.application.service.RequestLogBuffer
import org.stuvvion.stuvcommerce.observability.domain.model.RequestLog
import org.stuvvion.stuvcommerce.shared.adapter.input.web.ERROR_CODE_ATTRIBUTE
import org.stuvvion.stuvcommerce.shared.adapter.input.web.REQUEST_ID_HEADER
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import reactor.core.publisher.Mono

/**
 * Registra las peticiones de cada organización (panel y tienda) y devuelve `X-Request-Id`. Va después de la seguridad, que es quien identifica a la
 * organización: un 401 por clave inválida no pertenece a ninguna. Consultar la propia observabilidad no cuenta como tráfico.
 */
class RequestLogFilter(private val buffer: RequestLogBuffer, private val clock: Clock) : WebFilter, Ordered {

    override fun getOrder() = Ordered.LOWEST_PRECEDENCE

    override fun filter(exchange: ServerWebExchange, chain: WebFilterChain): Mono<Void> {
        val path = exchange.request.path.pathWithinApplication()
        if (OWN.matches(path)) return chain.filter(exchange)
        return ReactiveSecurityContextHolder.getContext()
            .map { ctx -> Optional.ofNullable(ctx.authentication?.let { runCatching { it.organizationId() }.getOrNull() }) }.defaultIfEmpty(Optional.empty())
            .flatMap { org -> if (org.isEmpty) chain.filter(exchange) else recorded(exchange, chain, org.get()) }
    }

    private fun recorded(exchange: ServerWebExchange, chain: WebFilterChain, org: UUID): Mono<Void> {
        val requestId = UUID.randomUUID()
        val start = System.nanoTime()
        exchange.response.headers.set(REQUEST_ID_HEADER, requestId.toString())
        var failure: Throwable? = null
        return chain.filter(exchange).doOnError { failure = it }.doFinally {
            runCatching { buffer.record(entry(exchange, org, requestId, start, failure)) }
        }
    }

    private fun entry(ex: ServerWebExchange, org: UUID, requestId: UUID, start: Long, failure: Throwable?) = RequestLog(
        org, requestId, ex.request.method.name().take(8),
        (ex.getAttribute<PathPattern>(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)?.patternString?.takeUnless { it == "/**" } ?: "(no route)").take(200),
        when (failure) {
            null -> ex.response.statusCode?.value() ?: 200
            is org.springframework.web.ErrorResponse -> failure.statusCode.value()
            else -> 500
        },
        ((System.nanoTime() - start) / 1_000_000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
        (ex.getAttribute<String>(ERROR_CODE_ATTRIBUTE) ?: failure?.javaClass?.simpleName)?.take(80),
        ex.request.headers.getFirst("User-Agent")?.replace("\u0000", "")?.take(255), clock.instant(),
    )

    private companion object {
        val OWN: PathPattern = PathPatternParser.defaultInstance.parse("/api/v1/admin/observability/**")
    }
}
