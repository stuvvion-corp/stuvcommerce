package org.stuvvion.stuvcommerce.payments

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.math.BigDecimal
import java.net.InetSocketAddress
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import org.stuvvion.stuvcommerce.shared.domain.TaxedAmount
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.springframework.web.reactive.function.client.WebClient
import org.stuvvion.stuvcommerce.payments.adapter.output.nuvei.NuveiAuth
import org.stuvvion.stuvcommerce.payments.adapter.output.nuvei.NuveiPaymentGateway
import org.stuvvion.stuvcommerce.payments.adapter.output.security.AesGcmSecretCipher
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayCharge
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayRefundOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.NuveiAccountRepository
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerification
import org.stuvvion.stuvcommerce.payments.application.service.NuveiAccountService
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiAccount
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiEnvironment

/** Contra un servidor HTTP local que responde como documenta https://developers.paymentez.com/api/. No contacta con Nuvei. */
class NuveiPaymentGatewayTest {
    private val org = UUID.randomUUID()
    private val cipher = AesGcmSecretCipher(Base64.getEncoder().encodeToString(ByteArray(32) { it.toByte() }))
    private val account = NuveiAccount(
        org, NuveiEnvironment.TEST, "APP-SERVER", cipher.encrypt("server-key", NuveiAccountService.context(org)), "APP-CLIENT", "client-key", BigDecimal("15.00"), true, Instant.EPOCH,
    )
    private var stored: NuveiAccount? = account
    private val accounts = object : NuveiAccountRepository {
        override suspend fun find(org: UUID) = stored?.takeIf { it.organizationId == org }
        override suspend fun save(account: NuveiAccount) { stored = account }
    }
    private data class Request(val method: String, val path: String, val token: String?, val body: String)
    private val requests = CopyOnWriteArrayList<Request>()
    private var respond: (HttpExchange, Request) -> Pair<Int, String> = { _, _ -> 200 to "{}" }
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            val r = Request(ex.requestMethod, ex.requestURI.path, ex.requestHeaders.getFirst("Auth-Token"), ex.requestBody.readBytes().decodeToString()).also(requests::add)
            val (status, body) = respond(ex, r)
            if (status == 0) { ex.close(); return@createContext }
            ex.sendResponseHeaders(status, body.toByteArray().size.toLong()); ex.responseBody.use { it.write(body.toByteArray()) }
        }
        start()
    }
    private fun gateway(url: String = "http://127.0.0.1:${server.address.port}", timeout: Duration = Duration.ofSeconds(5)) =
        NuveiPaymentGateway(WebClient.create(), accounts, cipher, mapOf(NuveiEnvironment.TEST to url), Clock.systemUTC(), timeout)
    private fun charge(amount: Long = 1150, currency: String = "USD") = GatewayCharge(org, UUID.randomUUID(), amount, currency, "card-token", "ana@example.com")
    private fun tx(status: String, detail: Int, amount: String = "11.50", id: String = "PR-1") =
        """{"transaction":{"status":"$status","status_detail":$detail,"id":"$id","amount":$amount,"dev_reference":"ref","message":"msg"}}"""

    @AfterTest fun stop() = server.stop(0)

    @Test fun `an approved debit is captured and sends the tax breakdown`() = runBlocking<Unit> {
        respond = { _, _ -> 200 to tx("success", 3) }
        val c = charge()
        assertEquals(GatewayOutcome.Captured("PR-1"), gateway().capture(c))
        val r = requests.single()
        assertEquals("POST" to "/v2/transaction/debit/", r.method to r.path)
        val body = Json.parseToJsonElement(r.body).jsonObject
        val order = body.getValue("order").jsonObject
        assertEquals(c.paymentId.toString(), order.getValue("dev_reference").jsonPrimitive.content)
        assertEquals(BigDecimal("11.50"), order.getValue("amount").jsonPrimitive.content.toBigDecimal())
        assertEquals(BigDecimal("10.00"), order.getValue("taxable_amount").jsonPrimitive.content.toBigDecimal())
        assertEquals(BigDecimal("1.50"), order.getValue("vat").jsonPrimitive.content.toBigDecimal())
        assertEquals("ana@example.com", body.getValue("user").jsonObject.getValue("id").jsonPrimitive.content)
        assertTrue(String(Base64.getDecoder().decode(r.token)).startsWith("APP-SERVER;"))
        assertFalse(r.body.contains("server-key"))
    }

    @Test fun `only the taxed part goes into taxable_amount when some products pay no VAT`() = runBlocking<Unit> {
        respond = { _, _ -> 200 to tx("success", 3, amount = "16.50") }
        gateway().capture(charge(1650).copy(taxed = listOf(TaxedAmount(null, 1150), TaxedAmount(0, 500))))
        val order = Json.parseToJsonElement(requests.single().body).jsonObject.getValue("order").jsonObject
        fun amount(name: String) = order.getValue(name).jsonPrimitive.content.toBigDecimal().setScale(2)
        assertEquals(listOf("16.50", "10.00", "1.50", "15.00").map(::BigDecimal), listOf(amount("amount"), amount("taxable_amount"), amount("vat"), amount("tax_percentage")))
    }

    @Test fun `declines, challenges and rejected requests are final`() = runBlocking<Unit> {
        val cases = listOf(200 to tx("failure", 9), 200 to tx("pending", 36), 403 to """{"error":{"type":"Invalid card"}}""", 401 to """{"error":{"type":"Invalid Token"}}""")
        for (reply in cases) { respond = { _, _ -> reply }; assertIs<GatewayOutcome.Declined>(gateway().capture(charge()), reply.second) }
    }

    @Test fun `anything that may have charged stays unknown`() = runBlocking<Unit> {
        respond = { _, _ -> 200 to tx("pending", 1) }
        assertEquals(GatewayOutcome.Unknown("pending", "PR-1"), gateway().capture(charge()))
        respond = { _, _ -> 200 to tx("success", 3, amount = "1.00") }
        assertEquals(GatewayOutcome.Unknown("amount_mismatch", "PR-1"), gateway().capture(charge()))
        respond = { _, _ -> 500 to "boom" }
        assertIs<GatewayOutcome.Unknown>(gateway().capture(charge()))
        respond = { _, _ -> Thread.sleep(600); 200 to tx("success", 3) }
        assertEquals(GatewayOutcome.Unknown("nuvei_timeout"), gateway(timeout = Duration.ofMillis(200)).capture(charge()))
    }

    @Test fun `only a connection that never opened can be sent again`() = runBlocking<Unit> {
        assertIs<GatewayOutcome.NotProcessed>(gateway("http://127.0.0.1:1").capture(charge()))
    }

    @Test fun `nothing is sent without an enabled account or in another currency`() = runBlocking<Unit> {
        assertIs<GatewayOutcome.Declined>(gateway().capture(charge(currency = "EUR")))
        stored = account.copy(enabled = false)
        assertIs<GatewayOutcome.Declined>(gateway().capture(charge()))
        assertFalse(gateway().ready(org))
        assertEquals(0, requests.size)
    }

    @Test fun `a refund checks the transaction first and is not repeated`() = runBlocking<Unit> {
        var refunded = false
        respond = { _, r ->
            if (r.method == "POST") { refunded = true; 500 to "lost" } else 200 to if (refunded) tx("cancelled", 7) else tx("success", 3)
        }
        assertEquals(GatewayRefundOutcome.Refunded, gateway().refund(org, "PR-1"))     // respuesta perdida: lo confirma la consulta
        assertEquals(GatewayRefundOutcome.Refunded, gateway().refund(org, "PR-1"))     // repetido: no vuelve a pedirlo
        assertEquals(1, requests.count { it.method == "POST" })
    }

    @Test fun `an unconfirmed refund is not reported as done`() = runBlocking<Unit> {
        respond = { _, r -> if (r.method == "POST") 500 to "" else 200 to tx("success", 3) }
        assertIs<GatewayRefundOutcome.Unavailable>(gateway().refund(org, "PR-1"))
    }

    @Test fun `a transaction is read with its reference and amount`() = runBlocking<Unit> {
        respond = { _, _ -> 200 to tx("success", 3) }
        assertEquals(GatewayTransaction("PR-1", GatewayTransaction.State.CAPTURED, "ref", 1150, "msg"), gateway().transaction(org, "PR-1"))
        assertEquals(null, gateway().transaction(org, "../../v2/card"))
        assertEquals(1, requests.size)
    }

    /** Vectores publicados por Paymentez para los dos algoritmos. */
    @Test fun `both documented stoken algorithms are computed as published`() {
        assertEquals("6ce8b2b742cf4d99462b19146ee98a7e340f8ff92586416dba4f02bc88ddf9a1", NuveiAuth.hmacStoken("123", "HF", "123456", "2GYx7SdjmbucLKE924JVFcmCl8t6nB"))
        assertEquals("e242e78ae5f1ed162966f0eacaa0af01", NuveiAuth.legacyStoken("123", "HF", "123456", "2GYx7SdjmbucLKE924JVFcmCl8t6nB"))
    }

    @Test fun `a webhook is accepted only with a valid signature for this account`() = runBlocking<Unit> {
        fun body(stoken: String, app: String = "APP-SERVER") = """{"transaction":{"id":"PR-1","application_code":"$app","stoken":"$stoken"},"user":{"id":"ana@example.com"}}"""
        val ok = NuveiAuth.hmacStoken("PR-1", "APP-SERVER", "ana@example.com", "server-key")
        val g = gateway()
        assertEquals(WebhookVerification.Authentic("PR-1"), g.verify(org, body(ok)))
        assertEquals(WebhookVerification.Authentic("PR-1"), g.verify(org, body(NuveiAuth.legacyStoken("PR-1", "APP-SERVER", "ana@example.com", "server-key"))))
        assertEquals(WebhookVerification.Rejected, g.verify(org, body(ok.dropLast(1) + "x")))
        assertEquals(WebhookVerification.Rejected, g.verify(org, body(ok, app = "OTHER")))
        assertEquals(WebhookVerification.Rejected, g.verify(UUID.randomUUID(), body(ok)))
        assertEquals(WebhookVerification.Rejected, g.verify(org, "not json"))
    }

    @Test fun `stored credentials cannot be moved to another organization`() {
        val value = cipher.encrypt("secret", "nuvei:a")
        assertNotEquals(value, cipher.encrypt("secret", "nuvei:a"))
        assertEquals("secret", cipher.decrypt(value, "nuvei:a"))
        assertTrue(runCatching { cipher.decrypt(value, "nuvei:b") }.isFailure)
        assertTrue(runCatching { AesGcmSecretCipher("") }.isFailure)
    }
}
