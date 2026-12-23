package org.stuvvion.stuvcommerce.notifications.adapter.input.scheduler

import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.stuvvion.stuvcommerce.notifications.application.service.NotificationService

class MailScheduler(private val notifications: NotificationService, private val batchSize: Int) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${stuvcommerce.mail.delay-ms:5000}")
    fun tick() {
        try { runBlocking { notifications.deliverDue(batchSize) } } catch (e: Exception) { log.warn("order mail delivery failed: {}", e.javaClass.simpleName) }
    }
}
