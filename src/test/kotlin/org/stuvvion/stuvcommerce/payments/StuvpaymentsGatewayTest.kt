package org.stuvvion.stuvcommerce.payments

import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Test
import org.springframework.web.reactive.function.client.WebClient
import org.stuvvion.stuvcommerce.payments.adapter.output.gateway.StuvpaymentsGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayCharge
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayOutcome
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction
import org.stuvvion.stuvcommerce.payments.domain.model.IntegrationSettings
import org.stuvvion.stuvcommerce.shared.domain.TaxedAmount
import reactor.core.publisher.Mono
import reactor.netty.http.server.HttpServer

class StuvpaymentsGatewayTest {
    private val org = UUID.randomUUID()
    private val gateway = StuvpaymentsGateway(WebClient.create(), "http://localhost:${fake.port()}") { "service-token" }

    @Test fun `it charges through the service API and reads the result back`() = runBlocking<Unit> {
        assertTrue(gateway.ready(org))
        val saved = gateway.save(org, "stripe", IntegrationSettings("Tienda", "TEST", mapOf("secretKey" to "sk_1"), true))
        assertEquals("stripe", saved.provider)
        assertEquals("secretKey", saved.fields.single().name)
        assertTrue(""""secretKey":"sk_1"""" in asked.last().second)

        val id = UUID.randomUUID()
        val charge = GatewayCharge(org, id, 2300, "USD", "https://tienda.example.com/gracias", "ana@example.com", listOf(TaxedAmount(0, 300), TaxedAmount(15, 2000)))
        assertEquals(GatewayOutcome.Redirect(id.toString(), "https://cobros.example.com/p/t"), gateway.capture(charge))
        val sent = asked.last().second
        assertTrue(""""vatPercent":15""" in sent && """"reference":"$id"""" in sent && """"returnUrl":"https://tienda.example.com/gracias"""" in sent)
        assertEquals(GatewayTransaction.State.CAPTURED, gateway.transaction(org, id.toString())!!.state)
        assertTrue(gateway.capture(charge.copy(token = "tok_1")) is GatewayOutcome.Declined)
    }

    companion object {
        private val asked = CopyOnWriteArrayList<Pair<String, String>>()
        private const val INTEGRATION = """{"provider":"stripe","name":"Stripe","description":"d","configured":true,"enabled":true,"displayName":"Tienda","environment":"TEST","callbackUrl":"https://x/w","updatedAt":null,"fields":[{"name":"secretKey","label":"Clave","hidden":true,"hint":"","value":""}]}"""

        private val fake = HttpServer.create().port(0).handle { req, res ->
            req.receive().aggregate().asString().defaultIfEmpty("").flatMap { body ->
                val path = req.uri().substringAfterLast("/organizations/").substringAfter('/')
                asked += path to body
                val reply = when {
                    req.requestHeaders()["Authorization"] != "Bearer service-token" -> null
                    path == "integrations" -> "[$INTEGRATION]"
                    path.startsWith("integrations/") -> INTEGRATION
                    path == "charges" -> """{"status":"PENDING","amountCents":2300,"url":"https://cobros.example.com/p/t"}"""
                    else -> """{"status":"PAID","amountCents":2300,"url":"https://cobros.example.com/p/t"}"""
                }
                res.status(if (reply == null) 401 else 200).header("Content-Type", "application/json").sendString(Mono.just(reply ?: "{}")).then()
            }
        }.bindNow()

        @JvmStatic @AfterAll fun stop() = fake.disposeNow()
    }
}
