package org.stuvvion.stuvcommerce.carts.adapter.input.scheduler

import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.stuvvion.stuvcommerce.carts.application.service.CartService

class CartReminderScheduler(private val carts: CartService) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${stuvcommerce.mail.cart-reminder-delay-ms:600000}")
    fun tick() {
        try { runBlocking { carts.remindAbandoned(BATCH) } } catch (e: Exception) { log.warn("cart reminders failed: {}", e.javaClass.simpleName) }
    }

    private companion object { const val BATCH = 50 }
}
