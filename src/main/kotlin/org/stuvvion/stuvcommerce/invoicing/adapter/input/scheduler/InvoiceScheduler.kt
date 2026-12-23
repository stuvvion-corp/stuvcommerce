package org.stuvvion.stuvcommerce.invoicing.adapter.input.scheduler

import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.stuvvion.stuvcommerce.invoicing.application.service.InvoicingService

class InvoiceScheduler(private val invoicing: InvoicingService, private val batchSize: Int) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${stuvcommerce.invoicing.delay-ms:5000}")
    fun tick() {
        try { runBlocking { invoicing.processDue(batchSize) } } catch (e: Exception) { log.warn("invoice processing failed: {}", e.javaClass.simpleName) }
    }
}
