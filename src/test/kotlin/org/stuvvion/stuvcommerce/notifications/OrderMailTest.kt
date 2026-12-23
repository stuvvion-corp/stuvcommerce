package org.stuvvion.stuvcommerce.notifications

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.coroutines.runBlocking
import org.springframework.web.reactive.function.client.WebClient
import org.stuvvion.stuvcommerce.notifications.adapter.output.mail.ResendMailSender
import org.stuvvion.stuvcommerce.notifications.api.NoticeLine
import org.stuvvion.stuvcommerce.notifications.api.OrderNotice
import org.stuvvion.stuvcommerce.notifications.application.port.output.Delivery
import org.stuvvion.stuvcommerce.notifications.application.service.MailTexts
import org.stuvvion.stuvcommerce.notifications.domain.model.Mail
import org.stuvvion.stuvcommerce.notifications.domain.model.MailContent
import org.stuvvion.stuvcommerce.notifications.domain.model.MailKind

class OrderMailTest {
    private val notice = OrderNotice(
        UUID.fromString("0a1b2c3d-0000-4000-8000-000000000000"), "ana@example.com", "USD", listOf(NoticeLine("Taza <b>roja</b>", 2, 3000)),
        3000, 300, "NAVIDAD10", 350, "A domicilio", 3050, "Servientrega", "G-1", "https://example.com/g?a=1&b=\"2",
    )

    @Test fun `the confirmation breaks down the total in the language of the store`() {
        val es = MailTexts.of("es-EC").render(MailKind.CONFIRMED, "Café & Té", notice, canReply = true)
        assertEquals("Recibimos tu pedido #0a1b2c3d", es.subject)
        assertContains(es.text, "2 × Taza <b>roja</b>: "); assertContains(es.text, "Descuento NAVIDAD10: "); assertContains(es.text, "30,50"); assertContains(es.text, "Responde a este correo")
        assertContains(es.html, "Taza &lt;b&gt;roja&lt;/b&gt;"); assertContains(es.html, "Café &amp; Té"); assertFalse("<b>roja" in es.html)
        assertContains(MailTexts.of("en-US").render(MailKind.CONFIRMED, "Shop", notice, canReply = false).text, "Total: $30.50")
        assertContains(MailTexts.of(null).render(MailKind.REFUNDED, "Tienda", notice.copy(currency = "???"), canReply = false).text, "??? 30.50")
    }

    @Test fun `the shipping mail links to the carrier`() {
        val mail = MailTexts.of("es-EC").render(MailKind.SHIPPED, "Tienda", notice, canReply = true)
        assertContains(mail.html, "href=\"https://example.com/g?a=1&amp;b=&quot;2\""); assertContains(mail.text, "Guía: G-1"); assertFalse("Total" in mail.text)
    }

    @Test fun `it sends as the merchant from the platform address and tells a refusal from an outage`() {
        var status = 200; var body = ""; var key: String? = null
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/emails") { ex -> body = ex.requestBody.readBytes().decodeToString(); key = ex.requestHeaders.getFirst("Idempotency-Key"); ex.sendResponseHeaders(status, -1); ex.close() }
            start()
        }
        try {
            val sender = ResendMailSender(WebClient.create("http://127.0.0.1:${server.address.port}"), "re_test", "pedidos@example.com")
            val mail = Mail(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), MailKind.SHIPPED, "ana@example.com", "Café \"X\" <a@b.c>\r\nBcc: z", "tienda@example.com", MailContent("s", "h", "t"), 0, Instant.now())
            fun send() = runBlocking { sender.send(mail) }
            assertEquals(Delivery.SENT, send())
            assertContains(body, """"from":"\"Café X a@b.cBcc: z\" <pedidos@example.com>""""); assertContains(body, """"reply_to":"tienda@example.com""""); assertEquals(mail.id.toString(), key)
            status = 422; assertEquals(Delivery.REJECTED, send())
            status = 429; assertEquals(Delivery.RETRY, send())
        } finally { server.stop(0) }
        assertFalse(ResendMailSender(WebClient.create(), "", "a@example.com").configured)
    }
}
