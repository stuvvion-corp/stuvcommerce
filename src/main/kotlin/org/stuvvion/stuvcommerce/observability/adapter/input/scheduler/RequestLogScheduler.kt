package org.stuvvion.stuvcommerce.observability.adapter.input.scheduler

import java.time.Clock
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.DisposableBean
import org.springframework.scheduling.annotation.Scheduled
import org.stuvvion.stuvcommerce.observability.application.service.RequestLogBuffer

/** Guarda la cola de registros y borra los que superan la retención. */
class RequestLogScheduler(private val buffer: RequestLogBuffer, private val retention: Duration, private val clock: Clock) : DisposableBean {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${stuvcommerce.observability.flush-delay-ms:2000}")
    fun flush() = quietly("flush") { buffer.flush() }

    @Scheduled(fixedDelayString = "PT6H", initialDelayString = "PT1M")
    fun prune() = quietly("prune") { buffer.prune(clock.instant().minus(retention)) }

    /** Lo pendiente al apagar no se pierde en cada despliegue. */
    override fun destroy() = flush()

    private fun quietly(what: String, task: suspend () -> Unit) {
        try { runBlocking { task() } } catch (e: Exception) { log.warn("request log {} failed: {}", what, e.javaClass.simpleName) }
    }
}
