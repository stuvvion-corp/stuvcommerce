package org.stuvvion.stuvcommerce.carts

import org.stuvvion.stuvcommerce.customers.domain.model.TradeAccount
import org.stuvvion.stuvcommerce.customers.adapter.output.persistence.R2dbcTradeRepository
import org.stuvvion.stuvcommerce.customers.application.service.TradeService
import org.stuvvion.stuvcommerce.shared.domain.Tender
import org.stuvvion.stuvcommerce.saga.application.port.input.PosQuoteCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.PosSaleCommand
import org.stuvvion.stuvcommerce.giftcards.application.service.GiftCardService
import org.stuvvion.stuvcommerce.giftcards.adapter.output.persistence.R2dbcGiftCardRepository
import org.stuvvion.stuvcommerce.invoicing.api.BuyerTaxData
import org.stuvvion.stuvcommerce.invoicing.api.TaxIdType
import org.stuvvion.stuvcommerce.invoicing.application.port.input.EmissionPointOption
import org.stuvvion.stuvcommerce.invoicing.application.port.output.Emission
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoiceIssuer
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoicingUnavailable
import org.stuvvion.stuvcommerce.invoicing.application.service.InvoicingService
import org.stuvvion.stuvcommerce.invoicing.adapter.output.persistence.R2dbcInvoicingRepository
import org.stuvvion.stuvcommerce.invoicing.domain.model.CreditStatus
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceRequest
import org.stuvvion.stuvcommerce.invoicing.domain.model.SupportDocument
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoiceStatus
import org.stuvvion.stuvcommerce.invoicing.domain.model.InvoicingSettings
import tools.jackson.module.kotlin.jacksonObjectMapper
import java.math.BigDecimal
import java.time.Duration
import java.time.LocalDate
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Tag
import org.springframework.r2dbc.connection.R2dbcTransactionManager
import org.springframework.r2dbc.core.DatabaseClient
import org.springframework.r2dbc.core.awaitOne
import org.springframework.transaction.reactive.TransactionalOperator
import org.stuvvion.stuvcommerce.catalog.adapter.output.persistence.R2dbcCategoryRepository
import org.stuvvion.stuvcommerce.catalog.application.port.input.ProductInput
import org.stuvvion.stuvcommerce.catalog.application.port.input.VariantInput
import org.stuvvion.stuvcommerce.catalog.domain.model.ProductStatus
import org.stuvvion.stuvcommerce.orders.api.OrderCharges
import org.stuvvion.stuvcommerce.orders.application.service.FulfillmentService
import org.stuvvion.stuvcommerce.orders.domain.model.OrderStatus
import org.stuvvion.stuvcommerce.promotions.adapter.output.persistence.R2dbcDiscountRepository
import org.stuvvion.stuvcommerce.promotions.application.port.input.DiscountInput
import org.stuvvion.stuvcommerce.promotions.application.service.DiscountService
import org.stuvvion.stuvcommerce.promotions.domain.model.DiscountKind
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.LineRequest
import org.stuvvion.stuvcommerce.saga.application.port.input.QuoteCommand
import org.stuvvion.stuvcommerce.saga.application.service.CheckoutPricer
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shipping.adapter.output.persistence.R2dbcShippingRateRepository
import org.stuvvion.stuvcommerce.shipping.api.ShipmentUpdate
import org.stuvvion.stuvcommerce.shipping.application.port.input.ShippingRateInput
import org.stuvvion.stuvcommerce.carts.adapter.output.persistence.R2dbcCartRepository
import org.stuvvion.stuvcommerce.carts.application.port.input.Shopper
import org.stuvvion.stuvcommerce.carts.application.service.CartService
import org.stuvvion.stuvcommerce.carts.domain.model.CartLineIssue
import org.stuvvion.stuvcommerce.catalog.adapter.output.persistence.R2dbcProductRepository
import org.stuvvion.stuvcommerce.catalog.application.service.CatalogService
import org.stuvvion.stuvcommerce.customers.adapter.output.persistence.R2dbcCustomerRepository
import org.stuvvion.stuvcommerce.customers.adapter.output.security.BcryptPasswordHasher
import org.stuvvion.stuvcommerce.customers.application.port.input.AddressInput
import org.stuvvion.stuvcommerce.customers.application.service.CustomerService
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.inventory.adapter.output.persistence.R2dbcStockRepository
import org.stuvvion.stuvcommerce.inventory.application.service.InventoryService
import org.stuvvion.stuvcommerce.orders.adapter.output.persistence.R2dbcOrderRepository
import org.stuvvion.stuvcommerce.orders.application.service.OrderService
import org.stuvvion.stuvcommerce.payments.api.NoticeHealth
import org.stuvvion.stuvcommerce.payments.api.PaymentTotals
import org.stuvvion.stuvcommerce.payments.api.PaymentsAwaitingPerson
import org.stuvvion.stuvcommerce.payments.adapter.output.gateway.SandboxPaymentGateway
import org.stuvvion.stuvcommerce.payments.adapter.output.persistence.R2dbcNuveiAccountRepository
import org.stuvvion.stuvcommerce.payments.adapter.output.persistence.R2dbcPaymentHealth
import org.stuvvion.stuvcommerce.payments.adapter.output.persistence.R2dbcPaymentRepository
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayCharge
import org.stuvvion.stuvcommerce.payments.application.port.output.GatewayOutcome
import org.stuvvion.stuvcommerce.payments.application.port.output.PaymentGateway
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerification
import org.stuvvion.stuvcommerce.payments.application.port.output.WebhookVerifier
import org.stuvvion.stuvcommerce.payments.application.port.input.WebhookResult
import org.stuvvion.stuvcommerce.payments.application.service.PaymentResolutionService
import org.stuvvion.stuvcommerce.payments.application.service.PaymentService
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiAccount
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiEnvironment
import org.stuvvion.stuvcommerce.payments.domain.model.PaymentStatus
import org.stuvvion.stuvcommerce.saga.adapter.output.persistence.R2dbcCheckoutHealth
import org.stuvvion.stuvcommerce.saga.adapter.output.persistence.R2dbcSagaRepository
import org.stuvvion.stuvcommerce.saga.api.CheckoutTotals
import org.stuvvion.stuvcommerce.saga.application.port.input.CartCheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.service.CheckoutService
import org.stuvvion.stuvcommerce.saga.application.service.SagaOrchestrator
import org.stuvvion.stuvcommerce.saga.application.service.handler.ChargePaymentHandler
import org.stuvvion.stuvcommerce.saga.application.service.handler.CreateOrderHandler
import org.stuvvion.stuvcommerce.saga.application.service.handler.CreateShipmentHandler
import org.stuvvion.stuvcommerce.saga.application.service.handler.FinalizeHandler
import org.stuvvion.stuvcommerce.saga.application.service.handler.ReserveStockHandler
import org.stuvvion.stuvcommerce.saga.domain.model.RetryPolicy
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.shared.adapter.output.persistence.R2dbcTransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.notifications.adapter.output.persistence.R2dbcMailRepository
import org.stuvvion.stuvcommerce.notifications.application.port.output.Delivery
import org.stuvvion.stuvcommerce.notifications.application.port.output.MailSender
import org.stuvvion.stuvcommerce.notifications.application.service.NotificationService
import org.stuvvion.stuvcommerce.notifications.domain.model.Mail
import org.stuvvion.stuvcommerce.notifications.domain.model.MailKind
import org.stuvvion.stuvcommerce.notifications.domain.model.MailSettings
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shared.domain.TimeBucket
import org.stuvvion.stuvcommerce.shared.domain.UnauthenticatedException
import org.stuvvion.stuvcommerce.shipping.adapter.output.persistence.R2dbcShipmentRepository
import org.stuvvion.stuvcommerce.shipping.application.service.ShippingService
import org.stuvvion.stuvcommerce.stores.api.StoreDirectory
import org.stuvvion.stuvcommerce.support.MutableClock
import org.stuvvion.stuvcommerce.support.RecordingOutbox
import org.stuvvion.stuvcommerce.support.TestDatabase

/** Compra completa contra PostgreSQL REAL con los mismos servicios que producción: cuenta, carrito, cobro, y lo que pasa cuando algo falla a medias. */
@Tag("integration")
class CommerceFlowIT {
    private val clock = MutableClock()
    private val tx = R2dbcTransactionRunner(TransactionalOperator.create(R2dbcTransactionManager(dbh.connectionFactory)))
    private val gate = object : EntitlementsGate { override suspend fun forOrganization(organizationId: UUID) = OrgEntitlements(true, null, null) }
    private val stores = object : StoreDirectory { override suspend fun find(organizationId: UUID, storeId: UUID) = null; override suspend fun primary(organizationId: UUID) = null }

    /** Simulada, contando cobros, y con avisos cuyo cuerpo es el id de la transacción. */
    private class CountingGateway(private val inner: SandboxPaymentGateway = SandboxPaymentGateway()) : PaymentGateway by inner, WebhookVerifier {
        val charges = mutableListOf<GatewayCharge>()
        var hideTransactions = false
        var loseId = false
        /** El comprador paga fuera de la tienda; [paid] es lo que la pasarela dice después. */
        var redirect = false
        var paid = GatewayTransaction.State.PENDING
        var abandoned = false
        override suspend fun abandon(organizationId: UUID, gatewayRef: String) { abandoned = true; if (paid == GatewayTransaction.State.PENDING) paid = GatewayTransaction.State.DECLINED }
        override suspend fun capture(charge: GatewayCharge): GatewayOutcome {
            synchronized(charges) { charges += charge }
            if (redirect) return GatewayOutcome.Redirect(charge.paymentId.toString(), "https://pagos.example.com/p/${charge.paymentId}")
            return inner.capture(charge).let { if (loseId && it is GatewayOutcome.Unknown) GatewayOutcome.Unknown(it.reason) else it }
        }
        override suspend fun transaction(organizationId: UUID, gatewayRef: String): GatewayTransaction? = when {
            hideTransactions -> null
            redirect -> GatewayTransaction(gatewayRef, paid, gatewayRef, charges.last().amountCents, null)
            else -> inner.transaction(organizationId, gatewayRef)
        }
        override suspend fun verify(organizationId: UUID, body: String) = WebhookVerification.Authentic(body)
    }

    private val gateway = CountingGateway()
    private val inventory = InventoryService(R2dbcStockRepository(db), tx, clock)
    private val catalog = CatalogService(R2dbcProductRepository(db), R2dbcCategoryRepository(db), inventory, gate, tx, clock)
    private val shipping = ShippingService(R2dbcShipmentRepository(db), R2dbcShippingRateRepository(db), clock)
    private val discounts = DiscountService(R2dbcDiscountRepository(db), tx, clock)
    private val giftCards = GiftCardService(R2dbcGiftCardRepository(db), tx, clock)
    private val trade by lazy { TradeService(R2dbcTradeRepository(db), R2dbcCustomerRepository(db), tx, clock) }
    private class RecordingMail : MailSender {
        override val configured = true
        val sent = mutableListOf<Mail>()
        var result = Delivery.SENT
        override suspend fun send(mail: Mail): Delivery { if (result == Delivery.SENT) sent += mail; return result }
    }
    private val mail = RecordingMail()
    private val notifications = NotificationService(R2dbcMailRepository(db), mail, stores, clock)
    private class FakeInvoices : InvoiceIssuer {
        override val configured = true
        val emitted = mutableListOf<Pair<String, InvoiceRequest>>()
        var outcome = Emission.Outcome.IN_PROGRESS
        var down = false
        val credited = mutableListOf<Triple<String, SupportDocument, InvoiceRequest>>()
        override suspend fun creditNote(organizationId: UUID, emissionPointId: UUID, idempotencyKey: String, issueDate: LocalDate, support: SupportDocument, request: InvoiceRequest): Emission {
            credited += Triple(idempotencyKey, support, request)
            return Emission(UUID.randomUUID(), KEY, outcome, null)
        }
        override suspend fun emit(organizationId: UUID, emissionPointId: UUID, idempotencyKey: String, request: InvoiceRequest): Emission {
            if (down) throw InvoicingUnavailable("einvoicing_http_503")
            emitted += idempotencyKey to request
            return Emission(UUID.randomUUID(), KEY, outcome, null)
        }
        override suspend fun status(organizationId: UUID, externalId: UUID) = Emission(externalId, KEY, outcome, if (outcome == Emission.Outcome.REJECTED) "RECHAZADA" else null)
        override suspend fun emissionPoints(organizationId: UUID) = listOf(EmissionPointOption(POINT, "Mi tienda · 001-001"))
    }
    private val invoices = FakeInvoices()
    private val invoicing = InvoicingService(R2dbcInvoicingRepository(db, jacksonObjectMapper()), invoices, clock)
    private val orders = OrderService(R2dbcOrderRepository(db), notifications, invoicing, tx, clock)
    private val customers = CustomerService(R2dbcCustomerRepository(db), BcryptPasswordHasher(), tx, clock, notifications)
    private val carts = CartService(R2dbcCartRepository(db), catalog, inventory, customers, stores, tx, clock, notifications)
    private val paymentRepo = R2dbcPaymentRepository(db)
    private val payments = PaymentService(gateway, paymentRepo, clock)
    private val sagas = R2dbcSagaRepository(db)
    private val orchestrator = SagaOrchestrator(
        sagas,
        listOf(ReserveStockHandler(inventory, carts, discounts, giftCards, trade), CreateOrderHandler(orders), ChargePaymentHandler(orders, payments), CreateShipmentHandler(orders, shipping), FinalizeHandler(inventory, orders, carts, customers)),
        RecordingOutbox(), tx, clock, RetryPolicy(2, Duration.ofSeconds(2), Duration.ofSeconds(30)), Duration.ofSeconds(60),
    )
    private val checkout = CheckoutService(sagas, orchestrator, gate, orders, payments, carts, customers, catalog, discounts, CheckoutPricer(shipping, discounts, giftCards), invoicing, tx, clock, giftCards, trade)
    private val fulfillment = FulfillmentService(R2dbcOrderRepository(db), shipping, payments, inventory, notifications, invoicing, tx, clock, giftCards, trade)
    private val resolution = PaymentResolutionService(payments, paymentRepo, gateway, gateway, checkout, clock)

    private val org = UUID.randomUUID()
    private val guest = Shopper(org, null, null)
    private val address = SagaAddress("Ana Pérez", "Av. Principal 123", "Quito", "170150", "EC")

    private suspend fun product(sku: String = "CAFE", price: Long = 1000, stock: Long = 10) {
        products[sku] = catalog.create(org, ProductInput("Café $sku", "USD", listOf(VariantInput(sku, price)), status = ProductStatus.ACTIVE)).id
        inventory.setOnHand(org, sku, stock)
    }
    private val products = mutableMapOf<String, UUID>()
    private suspend fun reprice(price: Long, sku: String = "CAFE") = catalog.replace(org, products.getValue(sku), ProductInput("Café $sku", "USD", listOf(VariantInput(sku, price)), status = ProductStatus.ACTIVE))
    private suspend fun cartWith(quantity: Int = 2, shopper: Shopper = guest) = carts.open(shopper, "USD").cart.id.also { carts.setQuantity(shopper, it, "cafe", quantity) }
    private fun buy(cart: UUID, key: String = "key-" + UUID.randomUUID(), pay: String = "tok_ok", total: Long = 2000, token: String? = null, email: String? = "ana@example.com") =
        CartCheckoutCommand(org, key, cart, token, email, address, null, pay, total)
    private suspend fun register(email: String = "ana@example.com") = customers.register(org, email, "Ana", null, "una-clave-larga")

    @Test fun `a guest buys a cart, which is closed, and is recorded as a customer`() = runBlocking<Unit> {
        product()
        val cart = cartWith()
        val done = checkout.startFromCart(buy(cart))
        assertEquals("COMPLETED" to 2000L, done.status to done.totalCents)
        assertEquals(8, inventory.get(org, "CAFE").onHand)
        assertFailsWith<ConflictException> { carts.setQuantity(guest, cart, "CAFE", 1) }
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(cart)) }
        assertEquals(1, gateway.charges.size)
        val c = customers.list(org, 10, null, "ana").single()
        assertEquals("ana@example.com" to false, c.email to c.hasAccount)
        assertEquals(1, orders.list(org, 10, null, "Ana@example.com").size)
        assertEquals(0, orders.list(org, 10, null, "otra@example.com").size)
    }

    @Test fun `each order event is mailed once and the message is erased after sending`() = runBlocking<Unit> {
        product()
        notifications.save(org, MailSettings(contactEmail = " Tienda@Example.com ", senderName = "Café Andino"))
        val order = checkout.startFromCart(buy(cartWith())).orderId!!
        suspend fun deliver(): List<Mail> { mail.sent.clear(); clock.advance(Duration.ofSeconds(1)); notifications.deliverDue(1000); return mail.sent.filter { it.organizationId == org } }
        val first = deliver().associateBy { it.kind }
        assertEquals(setOf(MailKind.CONFIRMED, MailKind.NEW_ORDER), first.keys)
        assertEquals("ana@example.com" to "tienda@example.com", first.getValue(MailKind.CONFIRMED).let { it.to to it.replyTo })
        assertEquals("tienda@example.com" to "ana@example.com", first.getValue(MailKind.NEW_ORDER).let { it.to to it.replyTo })
        assertTrue(first.values.all { it.senderName == "Café Andino" && "2 × Café CAFE" in it.content.text })
        orders.confirm(org, orders.get(org, order).ref)                              // repetir el paso no repite los correos
        assertEquals(emptyList(), deliver())

        fulfillment.updateShipment(org, order, ShipmentUpdate(false, "Servientrega", "G-1", "https://example.com/g?a=1&b=2"))
        fulfillment.updateShipment(org, order, ShipmentUpdate(false, "Servientrega", "G-2", null))
        assertEquals(listOf(MailKind.SHIPPED), deliver().map { it.kind })
        fulfillment.refund(org, order, false)
        mail.result = Delivery.RETRY
        assertEquals(emptyList(), deliver())
        mail.result = Delivery.SENT
        assertEquals(emptyList(), deliver())                                          // espera un minuto antes de insistir
        clock.advance(Duration.ofMinutes(1))
        assertEquals(listOf(MailKind.REFUNDED), deliver().map { it.kind })
        val left = java.sql.DriverManager.getConnection(dbh.jdbcUrl, dbh.user, dbh.password).use { c ->
            c.createStatement().executeQuery("SELECT count(*) FROM notifications_mail WHERE org_id = '$org' AND (status <> 'SENT' OR recipient IS NOT NULL OR html IS NOT NULL)").let { it.next(); it.getInt(1) }
        }
        assertEquals(0, left)
    }

    @Test fun `each paid order gets its invoice, and a refund after it issues the credit note`() = runBlocking<Unit> {
        product(stock = 30)
        val billing = BuyerTaxData(TaxIdType.CEDULA, "1710034065", "Ana Pérez")
        suspend fun process() { clock.advance(Duration.ofMinutes(20)); invoicing.processDue(1000) }
        fun sentFor(order: UUID) = invoices.emitted.filter { it.first.startsWith("sc-$order") }

        // Sin activar no se pide ni se emite nada.
        val before = checkout.startFromCart(buy(cartWith())).orderId!!
        assertFailsWith<NotFoundException> { invoicing.document(org, before) }
        assertFailsWith<InvalidInputException> { invoicing.save(org, InvoicingSettings(true, UUID.randomUUID())) }
        invoicing.save(org, InvoicingSettings(true, POINT, 15))

        // Hasta USD 50 puede ser consumidor final; por encima hay que identificarse antes de cobrar.
        val small = checkout.startFromCart(buy(cartWith())).orderId!!
        val charges = gateway.charges.size
        assertFailsWith<InvalidInputException> { checkout.startFromCart(buy(cartWith(6), total = 6000)) }
        assertFailsWith<InvalidInputException> { checkout.startFromCart(buy(cartWith(6), total = 6000).copy(billing = billing.copy(idNumber = "123"))) }
        assertEquals(charges, gateway.charges.size)
        val big = checkout.startFromCart(buy(cartWith(6), total = 6000).copy(billing = billing)).orderId!!

        invoices.down = true
        process()
        assertEquals(InvoiceStatus.PENDING to "einvoicing_http_503", invoicing.document(org, big).let { it.status to it.error })
        invoices.down = false
        process()
        assertEquals("9999999999999", sentFor(small).single().second.buyer.idNumber)
        val request = sentFor(big).single().second
        assertEquals("05" to 6000L, request.buyer.idType to request.totalCents)
        assertEquals("ana@example.com", request.buyer.email)
        assertEquals(InvoiceStatus.SENT, invoicing.document(org, big).status)

        invoices.outcome = Emission.Outcome.AUTHORIZED
        process()
        val done = invoicing.document(org, big)
        assertEquals(InvoiceStatus.AUTHORIZED, done.status)
        fulfillment.refund(org, big, false)
        assertTrue(invoicing.document(org, big).creditNoteNeeded)
        process()
        val (key, support, credited) = invoices.credited.single { it.first.startsWith("sc-cn-$big") }
        assertEquals("sc-cn-$big-0", key)
        assertEquals(SupportDocument("001-001-000000007", LocalDate.of(2026, 12, 23)), support)
        assertEquals(6000L, credited.totalCents)
        val after = invoicing.document(org, big)
        assertEquals(CreditStatus.AUTHORIZED, after.credit.status)
        assertNull(after.request)
        process()
        assertEquals(1, invoices.credited.count { it.first.startsWith("sc-cn-$big") })
    }

    @Test fun `a refund before sending cancels the invoice and a rejected one is retried as a new emission`() = runBlocking<Unit> {
        product(stock = 30)
        invoicing.save(org, InvoicingSettings(true, POINT, 15))
        val cancelled = checkout.startFromCart(buy(cartWith())).orderId!!
        fulfillment.refund(org, cancelled, false)
        assertEquals(InvoiceStatus.CANCELLED, invoicing.document(org, cancelled).status)

        val order = checkout.startFromCart(buy(cartWith())).orderId!!
        invoices.outcome = Emission.Outcome.REJECTED
        clock.advance(Duration.ofSeconds(1)); invoicing.processDue(1000)
        assertEquals(InvoiceStatus.REJECTED, invoicing.document(org, order).status)
        assertEquals(InvoiceStatus.PENDING, invoicing.retry(org, order).status)
        invoices.outcome = Emission.Outcome.AUTHORIZED
        clock.advance(Duration.ofSeconds(1)); invoicing.processDue(1000)
        assertEquals(listOf("sc-$order-0", "sc-$order-1"), invoices.emitted.map { it.first }.filter { it.startsWith("sc-$order") })
        assertEquals(InvoiceStatus.AUTHORIZED, invoicing.document(org, order).status)
        assertTrue(invoices.emitted.none { it.first.startsWith("sc-$cancelled") })
    }

    @Test fun `a gift card pays part of a purchase, never twice, and gets the money back`() = runBlocking<Unit> {
        product(stock = 30)
        val issued = giftCards.issue(org, 1500, "usd", null, " Cumpleaños ")
        val balance = { runBlocking { giftCards.list(org).single().balanceCents } }
        val code = issued.code.lowercase()                                           // el comprador puede escribirlo como quiera
        val cart = cartWith()
        val quote = checkout.quote(QuoteCommand(org, cart, null, null, null, null, null, null, code))
        assertEquals(Triple(2000L, 1500L, 500L), Triple(quote.totalCents, quote.giftCardCents, quote.amountDueCents))

        // Si el cobro de la diferencia se rechaza, el saldo no se pierde.
        assertEquals("FAILED", checkout.startFromCart(buy(cart, pay = "tok_decline").copy(giftCardCode = code)).status)
        assertEquals(1500, balance())

        val done = checkout.startFromCart(buy(cart, key = "key-gift-0001").copy(giftCardCode = code))
        assertEquals("COMPLETED" to 2000L, done.status to done.totalCents)
        checkout.startFromCart(buy(cart, key = "key-gift-0001").copy(giftCardCode = code))
        assertEquals(500L, gateway.charges.last().amountCents)
        assertEquals(0, balance())
        val order = done.orderId!!
        assertEquals(1500, orders.get(org, order).charges.giftCardCents)
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(cartWith()).copy(giftCardCode = code)) }

        fulfillment.refund(org, order, false)
        assertEquals(1500, balance())
        // Cubriendo todo el total no hace falta otro medio de pago.
        val cheap = cartWith(1)
        val charges = gateway.charges.size
        assertEquals("COMPLETED", checkout.startFromCart(buy(cheap, total = 1000, pay = "").copy(giftCardCode = code)).status)
        assertEquals(charges, gateway.charges.size)
        assertEquals(500, balance())
    }

    @Test fun `a counter sale takes stock, is paid outside the gateway, has no shipment and can be refunded`() = runBlocking<Unit> {
        product()
        val lines = listOf(LineRequest("cafe", 2))
        assertEquals(2000, checkout.quote(PosQuoteCommand(org, lines)).totalCents)
        val sale = PosSaleCommand(org, "pos-key-0001", lines, Tender.CASH, 2000)
        val charges = gateway.charges.size
        val done = checkout.sell(sale)
        assertEquals("COMPLETED" to 2000L, done.status to done.totalCents)
        assertEquals(done.orderId, checkout.sell(sale).orderId)
        assertEquals(charges, gateway.charges.size)
        assertEquals(8, inventory.get(org, "CAFE").onHand)
        val order = orders.get(org, done.orderId!!)
        assertEquals(Tender.CASH to "", order.tender to order.customerEmail)
        assertEquals(0, customers.list(org, 10, null, null).size)
        assertTrue(shipping.forOrders(org, listOf(order.id)).isEmpty())
        assertFailsWith<ConflictException> { fulfillment.updateShipment(org, order.id, ShipmentUpdate(false, "x", "1", null)) }
        assertFailsWith<ConflictException> { checkout.sell(sale.copy(idempotencyKey = "pos-key-0002", expectedTotalCents = 1)) }
        fulfillment.refund(org, order.id, true)
        assertEquals(10, inventory.get(org, "CAFE").onHand)
    }

    @Test fun `a business customer gets their discount and buys on credit up to the limit until it is paid`() = runBlocking<Unit> {
        product(stock = 30)
        val session = register()
        val id = session.customer.id
        trade.save(org, TradeAccount(id, "Ferretería Andina", 10, 30, 3000, "usd"))
        val shopper = Shopper(org, id, session.token)
        val cart = cartWith(shopper = shopper)
        val quote = checkout.quote(QuoteCommand(org, cart, session.token, null, null, null, null, null))
        assertEquals(Triple(1800L, 10, 3000L), Triple(quote.totalCents, quote.tradeDiscountPercent, quote.creditAvailableCents))

        val charges = gateway.charges.size
        val done = checkout.startFromCart(buy(cart, pay = "", total = 1800, token = session.token).copy(onAccount = true))
        assertEquals("COMPLETED", done.status)
        assertEquals(charges, gateway.charges.size)
        assertEquals(Tender.ACCOUNT, orders.get(org, done.orderId!!).tender)
        assertEquals(1800, trade.statement(org, id).owedCents)
        // 1800 + 1800 pasa del cupo de 3000.
        val second = cartWith(shopper = shopper)
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(second, pay = "", total = 1800, token = session.token).copy(onAccount = true)) }
        // Vencido sin pagar: no hay más crédito.
        clock.advance(Duration.ofDays(31))
        assertEquals(0, trade.terms(org, id)!!.creditAvailableCents)
        val charge = trade.statement(org, id).charges.single()
        trade.settle(org, charge.ref)
        assertEquals(3000, trade.terms(org, id)!!.creditAvailableCents)
        // Un invitado no puede comprar a crédito.
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(cartWith(), pay = "").copy(onAccount = true)) }
    }

    @Test fun `two tabs paying the same cart at once charge it once`() = runBlocking<Unit> {
        product()
        val cart = cartWith()
        val results = (1..6).map { async(Dispatchers.Default) { runCatching { checkout.startFromCart(buy(cart)) } } }.awaitAll()
        assertEquals(1, results.count { it.isSuccess })
        assertTrue(results.mapNotNull { it.exceptionOrNull() }.all { it is ConflictException }, results.toString())
        assertEquals(1, gateway.charges.size)
    }

    @Test fun `a declined card leaves the cart open to try again`() = runBlocking<Unit> {
        product()
        val cart = cartWith()
        assertEquals("FAILED", checkout.startFromCart(buy(cart, pay = "tok_declined")).status)
        assertEquals(10, inventory.available(org, listOf("CAFE")).getValue("CAFE"))
        assertTrue(carts.get(guest, cart).readyForCheckout)
        assertEquals("COMPLETED", checkout.startFromCart(buy(cart)).status)
    }

    @Test fun `prices and stock are always current and a stale total is not charged`() = runBlocking<Unit> {
        product()
        val cart = cartWith()
        reprice(1500)
        assertEquals(3000, carts.get(guest, cart).subtotalCents)
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(cart, total = 2000)) }
        assertTrue(carts.get(guest, cart).readyForCheckout)                       // el intento fallido no lo dejó bloqueado
        inventory.setOnHand(org, "CAFE", 1)
        assertEquals(CartLineIssue.INSUFFICIENT_STOCK, carts.get(guest, cart).lines.single().issue)
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(cart, total = 3000)) }
        catalog.setStatus(org, products.getValue("CAFE"), ProductStatus.DRAFT)
        assertEquals(CartLineIssue.UNAVAILABLE, carts.get(guest, cart).lines.single().issue)
        assertEquals(0, gateway.charges.size)
    }

    @Test fun `when the answer of the gateway is lost it is looked up, never charged again`() = runBlocking<Unit> {
        product()
        val key = "key-" + UUID.randomUUID()
        val cart = cartWith()
        val first = checkout.startFromCart(buy(cart, key, pay = "tok_lost"))
        assertEquals("PROCESSING", first.status)
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(cart)) }  // otra clave: hay un pago en curso
        clock.advance(Duration.ofSeconds(5)); checkout.recoverDue(100)
        assertEquals("COMPLETED", checkout.get(org, first.id).status)
        assertEquals(1, gateway.charges.size)
    }

    @Test fun `a payment that cannot be looked up waits for the notification and then finishes by itself`() = runBlocking<Unit> {
        product()
        gateway.loseId = true
        val first = checkout.startFromCart(buy(cartWith(), pay = "tok_lost"))
        clock.advance(Duration.ofSeconds(5)); checkout.recoverDue(100)
        assertEquals("UNDER_REVIEW", checkout.get(org, first.id).status)
        val pending = resolution.list(org, PaymentStatus.PENDING, 10, null).single()
        assertTrue(pending.sent)
        gateway.hideTransactions = true
        assertEquals(WebhookResult.RETRY_LATER, resolution.handle(org, "sbx_${pending.id}"))
        gateway.hideTransactions = false
        assertEquals(WebhookResult.ACCEPTED, resolution.handle(org, "sbx_${pending.id}"))
        assertEquals(WebhookResult.ACCEPTED, resolution.handle(org, "sbx_${pending.id}"))      // repetido
        assertEquals("COMPLETED", checkout.get(org, first.id).status)
        assertEquals(1, gateway.charges.size)
    }

    @Test fun `a buyer who pays outside the store is awaited without using up retries`() = runBlocking<Unit> {
        product()
        gateway.redirect = true
        val first = checkout.startFromCart(buy(cartWith(), pay = "https://tienda.example.com/gracias"))
        assertEquals("PROCESSING", first.status)
        assertEquals("https://pagos.example.com/p/${gateway.charges.single().paymentId}", first.paymentUrl)
        repeat(5) { clock.advance(Duration.ofSeconds(11)); checkout.recoverDue(100) }
        assertEquals("PROCESSING", checkout.get(org, first.id).status)
        gateway.paid = GatewayTransaction.State.CAPTURED
        clock.advance(Duration.ofSeconds(11)); checkout.recoverDue(100)
        val done = checkout.get(org, first.id)
        assertEquals("COMPLETED", done.status)
        assertEquals(null, done.paymentUrl)
        assertEquals(1, gateway.charges.size)
    }

    @Test fun `an abandoned payment page is cancelled after its window and the cart reopens`() = runBlocking<Unit> {
        product()
        gateway.redirect = true
        val cart = cartWith()
        val first = checkout.startFromCart(buy(cart, pay = "https://tienda.example.com/gracias"))
        clock.advance(Duration.ofMinutes(31))
        repeat(3) { checkout.recoverDue(100); clock.advance(Duration.ofSeconds(61)) }
        assertTrue(gateway.abandoned)
        assertEquals("FAILED", checkout.get(org, first.id).status)
        assertTrue(carts.get(guest, cart).readyForCheckout)
    }

    @Test fun `the owner can declare that an unconfirmed payment never happened`() = runBlocking<Unit> {
        product()
        gateway.loseId = true
        val cart = cartWith()
        val first = checkout.startFromCart(buy(cart, pay = "tok_lost"))
        clock.advance(Duration.ofSeconds(5)); checkout.recoverDue(100)
        val pending = resolution.list(org, PaymentStatus.PENDING, 10, null).single()
        assertFailsWith<NotFoundException> { resolution.markNotCharged(UUID.randomUUID(), pending.id) }
        assertEquals(PaymentStatus.DECLINED, resolution.markNotCharged(org, pending.id).status)
        assertEquals("FAILED", checkout.get(org, first.id).status)
        assertTrue(carts.get(guest, cart).readyForCheckout)
        // La transacción aparece aprobada después: no se pierde, queda para revisión.
        resolution.handle(org, "sbx_${pending.id}")
        assertEquals(PaymentStatus.REVIEW, resolution.list(org, null, 10, null).single().status)
    }

    @Test fun `an outage before reaching the gateway is retried and charged once it is back`() = runBlocking<Unit> {
        product()
        val first = checkout.startFromCart(buy(cartWith(), pay = "tok_down"))
        assertEquals("PROCESSING", first.status)
        clock.advance(Duration.ofSeconds(5)); checkout.recoverDue(100)
        assertEquals(2, gateway.charges.size)
        assertEquals(1, gateway.charges.map { it.paymentId }.toSet().size)
        assertNull(resolution.list(org, null, 10, null).single().gatewayRef)
    }

    @Test fun `signing in claims the anonymous cart and merges it with the previous one`() = runBlocking<Unit> {
        product(); product("TE", 500)
        val session = register()
        val signedIn = Shopper(org, null, session.token)
        val own = cartWith(1, signedIn)
        assertEquals(own, carts.open(signedIn, "USD").cart.id)                    // un solo carrito abierto
        val anonymous = cartWith(2)
        carts.setQuantity(guest, anonymous, "TE", 3)
        val merged = carts.claim(signedIn, anonymous)
        assertEquals(own, merged.cart.id)
        assertEquals(mapOf("CAFE" to 3, "TE" to 3), merged.lines.associate { it.sku to it.quantity })
        assertFailsWith<NotFoundException> { carts.get(guest, anonymous) }
        assertFailsWith<NotFoundException> { carts.get(guest, own) }              // ya es de Ana: el id no basta
        val stranger = Shopper(org, null, register("otro@example.com").token)
        assertFailsWith<NotFoundException> { carts.setQuantity(stranger, own, "CAFE", 9) }
        assertFailsWith<NotFoundException> { checkout.startFromCart(buy(own, token = stranger.customerToken, total = 4500)) }
    }

    @Test fun `purchases appear in the account only when made while signed in`() = runBlocking<Unit> {
        product()
        checkout.startFromCart(buy(cartWith()))                                    // como invitada, con el mismo correo
        val session = register()                                                   // activa la ficha de invitada
        assertTrue(session.customer.hasAccount)
        assertEquals(0, orders.listForCustomer(org, session.customer.id, 10, null).size)
        val shopper = Shopper(org, null, session.token)
        checkout.startFromCart(buy(cartWith(shopper = shopper), token = session.token, email = null))
        assertEquals("ana@example.com", orders.listForCustomer(org, session.customer.id, 10, null).single().customerEmail)
        assertFailsWith<ConflictException> { register() }
    }

    @Test fun `repeated wrong passwords lock the account for a while`() = runBlocking<Unit> {
        register()
        repeat(5) { assertFailsWith<UnauthenticatedException> { customers.signIn(org, "ana@example.com", "incorrecta-123") } }
        assertFailsWith<UnauthenticatedException> { customers.signIn(org, "ana@example.com", "una-clave-larga") }
        clock.advance(Duration.ofMinutes(16))
        val session = customers.signIn(org, " ANA@example.com ", "una-clave-larga")
        assertFailsWith<UnauthenticatedException> { customers.signIn(org, "nadie@example.com", "una-clave-larga") }
        assertFailsWith<UnauthenticatedException> { customers.profile(UUID.randomUUID(), session.token) }
        customers.signOut(org, session.token)
        assertFailsWith<UnauthenticatedException> { customers.profile(org, session.token) }
        val later = customers.signIn(org, "ana@example.com", "una-clave-larga")
        clock.advance(Duration.ofDays(31))
        assertFailsWith<UnauthenticatedException> { customers.profile(org, later.token) }
    }

    @Test fun `addresses keep one default and belong to their customer`() = runBlocking<Unit> {
        val ana = register(); val otro = register("otro@example.com")
        fun input(label: String, default: Boolean = false) = AddressInput(label, "Ana", "Calle 1", "Quito", "170150", "ec", default)
        val home = customers.addAddress(org, ana.token, input("Casa"))
        val work = customers.addAddress(org, ana.token, input("Trabajo", true))
        assertEquals(listOf(work.id), customers.addresses(org, ana.token).filter { it.isDefault }.map { it.id })
        assertFailsWith<NotFoundException> { customers.updateAddress(org, otro.token, home.id, input("Robada")) }
        assertFailsWith<NotFoundException> { customers.removeAddress(org, otro.token, home.id) }
        assertNull(customers.address(org, otro.customer.id, home.id))
        customers.removeAddress(org, ana.token, home.id)
        assertEquals(1, customers.addresses(org, ana.token).size)
    }

    @Test fun `erasing a customer removes personal data and access but keeps the orders`() = runBlocking<Unit> {
        product()
        val ana = register()
        customers.addAddress(org, ana.token, AddressInput("Casa", "Ana", "Calle 1", "Quito", "170150", "EC", true))
        checkout.startFromCart(buy(cartWith(shopper = Shopper(org, null, ana.token)), token = ana.token))
        customers.erase(org, ana.customer.id)
        assertFailsWith<UnauthenticatedException> { customers.profile(org, ana.token) }
        assertFailsWith<UnauthenticatedException> { customers.signIn(org, "ana@example.com", "una-clave-larga") }
        assertFailsWith<NotFoundException> { customers.get(org, ana.customer.id) }
        assertEquals(1, orders.list(org, 10, null, null).size)
        val left = db.sql("SELECT (SELECT count(*) FROM customers_address WHERE customer_id = :c) + (SELECT count(*) FROM customers_customer WHERE id = :c AND (email LIKE 'ana%' OR name <> '')) AS n")
            .bind("c", ana.customer.id).map { r, _ -> r.get("n", Long::class.javaObjectType)!! }.awaitOne()
        assertEquals(0, left)
        assertNotEquals(ana.customer.id, register().customer.id)
    }

    @Test fun `the merchant sees how checkouts and payments are going`() = runBlocking<Unit> {
        product(stock = 50)
        val health = R2dbcCheckoutHealth(db)
        val money = R2dbcPaymentHealth(db)
        checkout.startFromCart(buy(cartWith()))
        checkout.startFromCart(buy(cartWith(), pay = "tok_declined"))
        gateway.loseId = true
        checkout.startFromCart(buy(cartWith(), pay = "tok_lost"))
        clock.advance(Duration.ofSeconds(5)); checkout.recoverDue(100)
        clock.advance(Duration.ofHours(1))
        val to = clock.instant(); val from = to.minus(Duration.ofDays(1))

        assertEquals(CheckoutTotals(3, 1, 1, 1, 0), health.totals(org, from, to))
        assertEquals(0, health.totals(UUID.randomUUID(), from, to).total)
        assertEquals(0, health.totals(org, from.minus(Duration.ofDays(1)), from).total)
        assertEquals(setOf("payment_declined", "payment_unconfirmed"), health.failures(org, from, to, 10).map { it.reason }.toSet())
        assertEquals(1, health.awaitingPerson(org))
        val hours = health.series(org, from, to, TimeBucket.HOUR)
        assertEquals(25, hours.size)
        assertEquals(listOf(3L), hours.map { it.total }.filter { it > 0 })
        assertEquals(3, health.series(org, from.minus(Duration.ofDays(6)), to, TimeBucket.DAY).sumOf { it.total })

        assertEquals(PaymentTotals(1, 1, 0), money.totals(org, from, to))
        assertEquals(1, money.declines(org, from, to, 10).single().count)
        assertEquals(PaymentsAwaitingPerson(1, 0), money.awaitingPerson(org))
    }

    @Test fun `gateway notices are counted only for merchants with an account`() = runBlocking<Unit> {
        val money = R2dbcPaymentHealth(db)
        val from = clock.instant()
        repeat(3) { money.count(org, WebhookResult.REJECTED, clock.instant()) }
        clock.advance(Duration.ofMinutes(1))
        assertEquals(NoticeHealth(0, 0, 0, null), money.notices(org, from, clock.instant()))
        R2dbcNuveiAccountRepository(db).save(NuveiAccount(org, NuveiEnvironment.TEST, "code", "cipher", "client", "key", BigDecimal("15.00"), true, clock.instant()))
        repeat(3) { money.count(org, WebhookResult.REJECTED, clock.instant()) }
        val last = clock.instant()
        money.count(org, WebhookResult.ACCEPTED, last)
        clock.advance(Duration.ofMinutes(1))
        assertEquals(NoticeHealth(1, 3, 0, last), money.notices(org, from, clock.instant()))
    }

    private suspend fun rate(name: String = "Quito", price: Long = 300, freeFrom: Long? = null, cities: List<String> = listOf("QUITO"), active: Boolean = true) =
        shipping.create(org, ShippingRateInput(name, "USD", price, freeFrom, listOf("EC"), cities, 1, 2, active, 0))
    private suspend fun code(code: String, kind: DiscountKind = DiscountKind.PERCENT, percent: Int? = 10, limit: Int? = null, once: Boolean = false) =
        discounts.create(org, DiscountInput(code, kind, percent, null, null, 0, limit, once, null, null, true))

    @Test fun `shipping and discount are charged, frozen in the order and shown in the quote`() = runBlocking<Unit> {
        product()
        val quito = rate(); rate("Gratis desde 50", 900, 5000, emptyList()); code("HOLA10")
        val cart = cartWith()
        val quote = checkout.quote(QuoteCommand(org, cart, null, null, "EC", " quitó ", quito.id, "hola10"))
        assertEquals(listOf(2000L, 200L, 2100L), listOf(quote.subtotalCents, quote.discountCents, quote.totalCents))
        assertEquals(listOf("Quito", "Gratis desde 50"), quote.shippingOptions.map { it.name })
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(cart, total = 2000).copy(shippingRateId = quito.id, discountCode = "HOLA10")) }
        assertEquals(0, discounts.list(org).single().used)                         // el intento fallido no gastó el código
        assertEquals("COMPLETED", checkout.startFromCart(buy(cart, total = 2100).copy(shippingRateId = quito.id, discountCode = "HOLA10")).status)
        reprice(9900)
        val order = orders.list(org, 10, null, null).single()
        assertEquals(OrderCharges(200, "HOLA10", 300, "Quito") to 2100L, order.charges to order.totalCents)
        assertEquals(2100, gateway.charges.single().amountCents)
        assertEquals(1, discounts.list(org).single().used)
    }

    @Test fun `the last use of a code is given to one purchase and comes back if the card is declined`() = runBlocking<Unit> {
        product(stock = 100); code("UNICO", limit = 1)
        val declined = buy(cartWith(), pay = "tok_declined", total = 1800).copy(discountCode = "UNICO")
        assertEquals("FAILED", checkout.startFromCart(declined).status)
        assertEquals(0, discounts.list(org).single().used)
        val carts = List(5) { cartWith() }
        val results = carts.map { async(Dispatchers.Default) { runCatching { checkout.startFromCart(buy(it, total = 1800).copy(discountCode = "UNICO")) } } }.awaitAll()
        assertEquals(1, results.count { it.isSuccess }, results.toString())
        assertEquals(1, discounts.list(org).single().used)
    }

    @Test fun `a code for one use per customer cannot be used twice at the same time`() = runBlocking<Unit> {
        product(stock = 100); code("BIENVENIDA", once = true)
        val results = List(4) { cartWith() }.map { async(Dispatchers.Default) { runCatching { checkout.startFromCart(buy(it, total = 1800).copy(discountCode = "BIENVENIDA")) } } }.awaitAll()
        assertEquals(1, results.count { it.isSuccess }, results.toString())
        assertEquals("COMPLETED", checkout.startFromCart(buy(cartWith(), total = 1800, email = "luis@example.com").copy(discountCode = "BIENVENIDA")).status)
        assertEquals(2, discounts.list(org).single().used)
    }

    @Test fun `the merchant ships an order and refunds it once, putting the stock back`() = runBlocking<Unit> {
        product()
        checkout.startFromCart(buy(cartWith()))
        val id = orders.list(org, 10, null, null).single().id
        suspend fun shipment() = shipping.forOrders(org, listOf(id)).getValue(id)
        assertEquals("CREATED" to null, shipment().status to shipment().tracking)
        assertFailsWith<NotFoundException> { fulfillment.updateShipment(UUID.randomUUID(), id, ShipmentUpdate(false, null, null, null)) }
        assertFailsWith<InvalidInputException> { fulfillment.updateShipment(org, id, ShipmentUpdate(false, null, null, "javascript:alert(1)")) }
        fulfillment.updateShipment(org, id, ShipmentUpdate(true, "Servientrega", "123", "https://example.com/123"))
        fulfillment.updateShipment(org, id, ShipmentUpdate(false, "Servientrega", "124", null))   // corregir la guía no lo devuelve a "enviado"
        assertEquals("DELIVERED" to "124", shipment().status to shipment().tracking)
        val refunds = List(4) { async(Dispatchers.Default) { runCatching { fulfillment.refund(org, id, restock = true) } } }.awaitAll()
        assertTrue(refunds.any { it.isSuccess })
        assertEquals(OrderStatus.REFUNDED, orders.get(org, id).status)
        assertEquals(10, inventory.get(org, "CAFE").onHand)
        assertEquals("DELIVERED", shipment().status)
        assertFailsWith<ConflictException> { fulfillment.updateShipment(org, id, ShipmentUpdate(false, null, null, null)) }
    }

    @Test fun `a purchase without a cart also pays for shipping`() = runBlocking<Unit> {
        product(); rate()
        val direct = CheckoutCommand(org, "key-directa-1", "ana@example.com", "USD", listOf(LineRequest("CAFE", 1)), address, "tok_ok")
        assertFailsWith<InvalidInputException> { checkout.start(direct) }
        val quito = shipping.list(org).single()
        assertEquals(1300, checkout.start(direct.copy(shippingRateId = quito.id)).totalCents)
        assertFailsWith<ConflictException> { checkout.start(direct.copy(idempotencyKey = "key-directa-2", address = address.copy(city = "Loja"))) }
    }

    private suspend fun delivered(kind: MailKind): List<Mail> {
        mail.sent.clear(); clock.advance(Duration.ofSeconds(1)); notifications.deliverDue(1000)
        return mail.sent.filter { it.organizationId == org && it.kind == kind }
    }
    private fun codeIn(m: Mail) = Regex("(?m)^(?:Código|Code): ([A-Z2-9]{8})$").find(m.content.text)!!.groupValues[1]

    @Test fun `a buyer resets the password with a mailed code that works once and closes other sessions`() = runBlocking<Unit> {
        val old = register()
        customers.requestPasswordReset(org, "nadie@example.com")
        assertEquals(emptyList(), delivered(MailKind.PASSWORD_RESET))
        customers.requestPasswordReset(org, " Ana@Example.com ")
        customers.requestPasswordReset(org, "ana@example.com")                       // antes de un minuto no se manda otro
        val code = codeIn(delivered(MailKind.PASSWORD_RESET).single())

        assertFailsWith<InvalidInputException> { customers.resetPassword(org, "ana@example.com", "AAAAAAAA", "otra-clave-larga") }
        assertFailsWith<InvalidInputException> { customers.resetPassword(org, "nadie@example.com", code, "otra-clave-larga") }
        val fresh = customers.resetPassword(org, "ana@example.com", code.lowercase(), "otra-clave-larga")
        assertEquals("ana@example.com", customers.profile(org, fresh.token).email)
        assertFailsWith<UnauthenticatedException> { customers.profile(org, old.token) }
        assertFailsWith<UnauthenticatedException> { customers.signIn(org, "ana@example.com", "una-clave-larga") }
        customers.signIn(org, "ana@example.com", "otra-clave-larga")
        assertFailsWith<InvalidInputException> { customers.resetPassword(org, "ana@example.com", code, "tercera-clave-larga") }
    }

    @Test fun `a reset code dies after five wrong tries or thirty minutes`() = runBlocking<Unit> {
        register()
        suspend fun ask(): String { clock.advance(Duration.ofMinutes(2)); customers.requestPasswordReset(org, "ana@example.com"); return codeIn(delivered(MailKind.PASSWORD_RESET).single()) }
        val first = ask()
        repeat(5) { assertFailsWith<InvalidInputException> { customers.resetPassword(org, "ana@example.com", "AAAAAAAA", "otra-clave-larga") } }
        assertFailsWith<InvalidInputException> { customers.resetPassword(org, "ana@example.com", first, "otra-clave-larga") }
        val second = ask()
        clock.advance(Duration.ofMinutes(31))
        assertFailsWith<InvalidInputException> { customers.resetPassword(org, "ana@example.com", second, "otra-clave-larga") }
    }

    @Test fun `an abandoned cart is reminded once, only if the store and the buyer allow it`() = runBlocking<Unit> {
        product()
        val yes = customers.register(org, "ana@example.com", "Ana", null, "una-clave-larga", cartReminders = true)
        val no = register("otro@example.com")
        cartWith(shopper = Shopper(org, null, yes.token))
        cartWith(shopper = Shopper(org, null, no.token))
        cartWith()                                                                   // invitado: no hay a quién escribir
        clock.advance(Duration.ofHours(25))
        carts.remindAbandoned(50)
        assertEquals(emptyList(), delivered(MailKind.CART_REMINDER))                // la tienda no lo activó

        notifications.save(org, MailSettings(cartReminders = true))
        carts.remindAbandoned(50)
        val sent = delivered(MailKind.CART_REMINDER).single()
        assertEquals("ana@example.com", sent.to)
        assertTrue("2 × Café CAFE" in sent.content.text)
        carts.remindAbandoned(50)
        assertEquals(emptyList(), delivered(MailKind.CART_REMINDER))
    }

    @Test fun `the sales report adds confirmed orders by day and product and keeps refunds apart`() = runBlocking<Unit> {
        product()
        checkout.startFromCart(buy(cartWith()))
        val refunded = checkout.startFromCart(buy(cartWith(1), total = 1000)).orderId!!
        fulfillment.refund(org, refunded, restock = false)
        val report = orders.salesReport(org, 7, "America/Guayaquil")
        val usd = report.currencies.single()
        assertEquals(listOf(1L, 2000L, 1L, 1000L), listOf(usd.orders, usd.salesCents, usd.refundedOrders, usd.refundedCents))
        assertEquals(7, usd.byDay.size)
        assertEquals(2000, usd.byDay.sumOf { it.salesCents })
        assertEquals(listOf("CAFE" to 2L), usd.topProducts.map { it.sku to it.quantity })
        assertEquals(emptyList(), orders.salesReport(UUID.randomUUID(), 7, "America/Guayaquil").currencies)
        assertFailsWith<InvalidInputException> { orders.salesReport(org, 7, "Marte/Olimpo") }
    }

    companion object {
        /** Clave de acceso con fecha 23/12/2026 y número 001-001-000000007. */
        val KEY = "23122026" + "01" + "1790012345001" + "1" + "001001" + "000000007" + "12345678" + "1" + "1"
        private val POINT: UUID = UUID.randomUUID()
        private val dbh = TestDatabase.start("postgres:17-alpine").migrate()
        private val db = DatabaseClient.create(dbh.connectionFactory)
    }
}
