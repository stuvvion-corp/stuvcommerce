package org.stuvvion.stuvcommerce.carts

import java.math.BigDecimal
import java.time.Duration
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
    private val stores = object : StoreDirectory { override suspend fun find(organizationId: UUID, storeId: UUID) = null }

    /** Simulada, contando cobros, y con avisos cuyo cuerpo es el id de la transacción. */
    private class CountingGateway(private val inner: SandboxPaymentGateway = SandboxPaymentGateway()) : PaymentGateway by inner, WebhookVerifier {
        val charges = mutableListOf<GatewayCharge>()
        var hideTransactions = false
        var loseId = false
        override suspend fun capture(charge: GatewayCharge): GatewayOutcome {
            synchronized(charges) { charges += charge }
            return inner.capture(charge).let { if (loseId && it is GatewayOutcome.Unknown) GatewayOutcome.Unknown(it.reason) else it }
        }
        override suspend fun transaction(organizationId: UUID, gatewayRef: String): GatewayTransaction? = if (hideTransactions) null else inner.transaction(organizationId, gatewayRef)
        override suspend fun verify(organizationId: UUID, body: String) = WebhookVerification.Authentic(body)
    }

    private val gateway = CountingGateway()
    private val catalog = CatalogService(R2dbcProductRepository(db), gate, clock)
    private val inventory = InventoryService(R2dbcStockRepository(db), tx, clock)
    private val orders = OrderService(R2dbcOrderRepository(db), tx, clock)
    private val customers = CustomerService(R2dbcCustomerRepository(db), BcryptPasswordHasher(), tx, clock)
    private val carts = CartService(R2dbcCartRepository(db), catalog, inventory, customers, stores, tx, clock)
    private val paymentRepo = R2dbcPaymentRepository(db)
    private val payments = PaymentService(gateway, paymentRepo, clock)
    private val sagas = R2dbcSagaRepository(db)
    private val orchestrator = SagaOrchestrator(
        sagas,
        listOf(ReserveStockHandler(inventory, carts), CreateOrderHandler(catalog, orders), ChargePaymentHandler(orders, payments), CreateShipmentHandler(orders, ShippingService(R2dbcShipmentRepository(db), clock)), FinalizeHandler(inventory, orders, carts, customers)),
        RecordingOutbox(), tx, clock, RetryPolicy(2, Duration.ofSeconds(2), Duration.ofSeconds(30)), Duration.ofSeconds(60),
    )
    private val checkout = CheckoutService(sagas, orchestrator, gate, orders, payments, carts, customers, tx, clock)
    private val resolution = PaymentResolutionService(payments, paymentRepo, gateway, gateway, checkout, clock)

    private val org = UUID.randomUUID()
    private val guest = Shopper(org, null, null)
    private val address = SagaAddress("Ana Pérez", "Av. Principal 123", "Quito", "170150", "EC")

    private suspend fun product(sku: String = "CAFE", price: Long = 1000, stock: Long = 10) { catalog.create(org, sku, "Café $sku", price, "USD"); inventory.setOnHand(org, sku, stock) }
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
        catalog.update(org, "CAFE", null, 1500, null)
        assertEquals(3000, carts.get(guest, cart).subtotalCents)
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(cart, total = 2000)) }
        assertTrue(carts.get(guest, cart).readyForCheckout)                       // el intento fallido no lo dejó bloqueado
        inventory.setOnHand(org, "CAFE", 1)
        assertEquals(CartLineIssue.INSUFFICIENT_STOCK, carts.get(guest, cart).lines.single().issue)
        assertFailsWith<ConflictException> { checkout.startFromCart(buy(cart, total = 3000)) }
        catalog.update(org, "CAFE", null, null, false)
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

    companion object {
        private val dbh = TestDatabase.start("postgres:17-alpine").migrate()
        private val db = DatabaseClient.create(dbh.connectionFactory)
    }
}
