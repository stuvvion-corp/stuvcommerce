package org.stuvvion.stuvcommerce.observability.application.service

import java.time.Instant
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicLong
import org.slf4j.LoggerFactory
import org.stuvvion.stuvcommerce.observability.application.port.output.RequestLogRepository
import org.stuvvion.stuvcommerce.observability.domain.model.RequestLog

/**
 * Cola en memoria entre la petición y la base: registrar nunca espera ni hace fallar una petición. Si la base no da abasto se
 * descartan registros (con aviso en el log), no peticiones.
 */
class RequestLogBuffer(private val repo: RequestLogRepository) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val queue = ArrayBlockingQueue<RequestLog>(10_000)
    private val dropped = AtomicLong()

    fun record(entry: RequestLog) { if (!queue.offer(entry)) dropped.incrementAndGet() }

    suspend fun flush(batch: Int = 500) {
        dropped.getAndSet(0).takeIf { it > 0 }?.let { log.warn("request log full: {} entries dropped", it) }
        do {
            val items = ArrayList<RequestLog>(batch)
            if (queue.drainTo(items, batch) > 0) repo.insert(items)
        } while (items.size == batch)
    }

    suspend fun prune(before: Instant) = repo.prune(before)
}
