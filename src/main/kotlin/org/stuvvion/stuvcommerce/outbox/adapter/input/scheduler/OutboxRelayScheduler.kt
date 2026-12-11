package org.stuvvion.stuvcommerce.outbox.adapter.input.scheduler

import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.stuvvion.stuvcommerce.outbox.application.service.OutboxService
import kotlinx.coroutines.runBlocking

class OutboxRelayScheduler(private val outbox: OutboxService, private val batchSize: Int) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${stuvcommerce.outbox.relay-delay-ms:2000}")
    fun tick() {
        try {
            val n = runBlocking { outbox.relayOnce(batchSize) }
            if (n > 0) log.debug("outbox relayed {} events", n)
        } catch (e: Exception) { log.warn("outbox relay failed: {}", e.javaClass.simpleName) }
    }
}
