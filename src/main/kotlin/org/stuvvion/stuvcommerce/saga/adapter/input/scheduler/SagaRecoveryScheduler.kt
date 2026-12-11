package org.stuvvion.stuvcommerce.saga.adapter.input.scheduler

import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.stuvvion.stuvcommerce.saga.application.service.CheckoutService

/** Reanuda sagas cuyo proceso murió o cuyo backoff venció. Varias instancias a la vez son seguras: el arrendamiento deja pasar solo a una por saga. */
class SagaRecoveryScheduler(private val checkout: CheckoutService, private val batchSize: Int) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${stuvcommerce.saga.recovery-delay-ms:5000}")
    fun tick() {
        try {
            val n = runBlocking { checkout.recoverDue(batchSize) }
            if (n > 0) log.info("saga recovery resumed {} instances", n)
        } catch (e: Exception) { log.warn("saga recovery failed: {}", e.javaClass.simpleName) }
    }
}
