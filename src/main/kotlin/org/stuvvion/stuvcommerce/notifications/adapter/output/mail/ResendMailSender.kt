package org.stuvvion.stuvcommerce.notifications.adapter.output.mail

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.reactive.awaitFirstOrNull
import kotlinx.coroutines.time.withTimeout
import org.slf4j.LoggerFactory
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import java.time.Duration
import kotlinx.coroutines.TimeoutCancellationException
import org.stuvvion.stuvcommerce.notifications.application.port.output.Delivery
import org.stuvvion.stuvcommerce.notifications.application.port.output.MailSender
import org.stuvvion.stuvcommerce.notifications.domain.model.Mail

/** API de Resend (`POST /emails`, con `Idempotency-Key`). [from] es la dirección verificada de la plataforma; el nombre visible es el del comercio. No registra destinatario ni contenido. */
class ResendMailSender(private val http: WebClient, private val apiKey: String, private val from: String) : MailSender {
    private val log = LoggerFactory.getLogger(javaClass)
    override val configured: Boolean = apiKey.isNotBlank() && from.isNotBlank()

    override suspend fun send(mail: Mail): Delivery {
        val body = buildMap {
            put("from", "\"${mail.senderName.filterNot { it.isISOControl() || it in "<>\"\\" }}\" <$from>")
            put("to", listOf(mail.to)); put("subject", mail.content.subject); put("html", mail.content.html); put("text", mail.content.text)
            mail.replyTo?.let { put("reply_to", it) }
        }
        return try {
            withTimeout(TIMEOUT) {
                http.post().uri("/emails").headers { it.setBearerAuth(apiKey); it.set("Idempotency-Key", mail.id.toString()) }.bodyValue(body).retrieve().toBodilessEntity().awaitFirstOrNull()
            }
            Delivery.SENT
        } catch (e: WebClientResponseException) {
            log.warn("order mail refused by the provider: {}", e.statusCode.value())
            // 400 y 422: datos que no van a cambiar. Lo demás (clave, límite, caída) puede arreglarse.
            if (e.statusCode.value() == 400 || e.statusCode.value() == 422) Delivery.REJECTED else Delivery.RETRY
        } catch (e: TimeoutCancellationException) {
            Delivery.RETRY
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("order mail not sent: {}", e.javaClass.simpleName)
            Delivery.RETRY
        }
    }

    private companion object { val TIMEOUT: Duration = Duration.ofSeconds(15) }
}
