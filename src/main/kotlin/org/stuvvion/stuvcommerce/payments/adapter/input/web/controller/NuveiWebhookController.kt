package org.stuvvion.stuvcommerce.payments.adapter.input.web.controller

import java.time.Clock
import java.util.UUID
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import org.stuvvion.stuvcommerce.payments.application.port.input.HandleNuveiWebhook
import org.stuvvion.stuvcommerce.payments.application.port.input.WebhookResult
import org.stuvvion.stuvcommerce.payments.application.port.output.NoticeCounter

/**
 * Avisos de Nuvei, uno por comercio. Sin sesión: la autenticidad la da la firma. Nunca se registra el cuerpo.
 * Códigos que define Paymentez: 200 recibido, 203 firma inválida; cualquier otro por debajo de 500 se reintenta durante 48 h. Un 5xx cancela los reintentos.
 */
@RestController
class NuveiWebhookController(private val webhooks: HandleNuveiWebhook, private val counter: NoticeCounter, private val clock: Clock) {
    private val log = LoggerFactory.getLogger(javaClass)

    @PostMapping("/webhooks/nuvei/{organizationId}")
    suspend fun receive(@PathVariable organizationId: UUID, @RequestBody(required = false) body: String?): ResponseEntity<Void> {
        val result = try {
            webhooks.handle(organizationId, body.orEmpty())
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.error("nuvei webhook failed organization={} error={}", organizationId, e.javaClass.simpleName)
            WebhookResult.RETRY_LATER
        }
        count(organizationId, result)
        return ResponseEntity.status(
            when (result) {
                WebhookResult.ACCEPTED -> HttpStatus.OK
                WebhookResult.REJECTED -> HttpStatus.NON_AUTHORITATIVE_INFORMATION.also { log.warn("nuvei webhook rejected organization={}", organizationId) }
                WebhookResult.RETRY_LATER -> HttpStatus.CONFLICT
            },
        ).build()
    }

    /** Contar es secundario: si falla, la respuesta a la pasarela no cambia. */
    private suspend fun count(organizationId: UUID, result: WebhookResult) {
        try { counter.count(organizationId, result, clock.instant()) } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.warn("nuvei webhook not counted: {}", e.javaClass.simpleName)
        }
    }
}
