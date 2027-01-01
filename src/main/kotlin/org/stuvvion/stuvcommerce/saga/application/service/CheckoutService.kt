package org.stuvvion.stuvcommerce.saga.application.service

import org.stuvvion.stuvcommerce.customers.api.TradeApi
import java.time.Clock
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.api.CatalogApi
import org.stuvvion.stuvcommerce.promotions.api.PromotionsApi
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutQuote
import org.stuvvion.stuvcommerce.saga.application.port.input.LineRequest
import org.stuvvion.stuvcommerce.saga.application.port.input.QuoteCommand
import org.stuvvion.stuvcommerce.saga.domain.model.SagaTotals
import org.stuvvion.stuvcommerce.carts.api.CartsApi
import org.stuvvion.stuvcommerce.customers.api.CustomersApi
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.giftcards.api.GiftCardsApi
import org.stuvvion.stuvcommerce.invoicing.api.InvoicingApi
import org.stuvvion.stuvcommerce.orders.api.OrdersApi
import org.stuvvion.stuvcommerce.payments.api.PaymentOutcomeListener
import org.stuvvion.stuvcommerce.payments.api.PaymentsApi
import org.stuvvion.stuvcommerce.saga.application.port.input.CartCheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.CheckoutView
import org.stuvvion.stuvcommerce.saga.application.port.input.ManageSagas
import org.stuvvion.stuvcommerce.saga.application.port.input.QueryCheckout
import org.stuvvion.stuvcommerce.saga.application.port.input.StartCheckout
import org.stuvvion.stuvcommerce.saga.application.port.output.SagaRepository
import org.stuvvion.stuvcommerce.saga.application.port.output.StepLogEntry
import org.stuvvion.stuvcommerce.saga.domain.model.SagaAddress
import org.stuvvion.stuvcommerce.saga.domain.model.SagaLine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaMachine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaState
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStatus
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.Tender
import org.stuvvion.stuvcommerce.saga.application.port.input.SellAtCounter
import org.stuvvion.stuvcommerce.saga.application.port.input.PosQuoteCommand
import org.stuvvion.stuvcommerce.saga.application.port.input.PosSaleCommand
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException

class CheckoutService(
    private val repo: SagaRepository,
    private val orchestrator: SagaOrchestrator,
    private val entitlements: EntitlementsGate,
    private val orders: OrdersApi,
    private val payments: PaymentsApi,
    private val carts: CartsApi,
    private val customers: CustomersApi,
    private val catalog: CatalogApi,
    private val promotions: PromotionsApi,
    private val pricer: CheckoutPricer,
    private val invoicing: InvoicingApi,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val giftCards: GiftCardsApi,
    private val trade: TradeApi,
) : StartCheckout, SellAtCounter, QueryCheckout, ManageSagas, PaymentOutcomeListener {

    override suspend fun start(cmd: CheckoutCommand): CheckoutView {
        validate(cmd.customerEmail, cmd.currency, cmd.lines, cmd.address, cmd.paymentToken)
        return launch(cmd.organizationId, cmd.idempotencyKey) { checkoutId ->
            val lines = cmd.lines.groupBy { it.sku }.map { (sku, same) ->
                val p = catalog.sellable(cmd.organizationId, sku) ?: throw ConflictException("product_unavailable: $sku")
                if (p.currency != cmd.currency) throw ConflictException("currency_mismatch: $sku")
                SagaLine(p.sku, same.sumOf { it.quantity }, p.name, p.unitCents, p.vatPercent)
            }
            purchase(cmd.organizationId, cmd.customerEmail, cmd.currency, lines, cmd.address, cmd.paymentToken, null, cmd.shippingRateId, cmd.discountCode, cmd.giftCardCode).also {
                invoicing.checkout(cmd.organizationId, checkoutId, cmd.currency, it.totals.totalOf(it.lines), cmd.billing)
            }
        }
    }

    override suspend fun startFromCart(cmd: CartCheckoutCommand): CheckoutView {
        val org = cmd.organizationId
        val customer = customers.authenticate(org, cmd.customerToken)
        return launch(org, cmd.idempotencyKey, online = !cmd.onAccount) { checkoutId ->
            val email = customer?.email ?: cmd.customerEmail?.trim()?.lowercase() ?: throw InvalidInputException("email is required")
            val address = when {
                cmd.address != null -> cmd.address
                customer != null && cmd.savedAddressId != null -> customers.address(org, customer.id, cmd.savedAddressId)
                    ?.let { SagaAddress(it.recipient, it.line1, it.city, it.postalCode, it.country) } ?: throw NotFoundException("address not found")
                else -> throw InvalidInputException("address is required")
            }
            val terms = customer?.let { trade.terms(org, it.id) }
            if (cmd.onAccount && terms?.creditAvailableCents == null) throw ConflictException("credit_not_available")
            val cart = carts.beginCheckout(org, cmd.cartId, customer?.id, checkoutId)
            purchase(org, email, cart.currency, cart.lines.map { SagaLine(it.sku, it.quantity, it.name, it.unitCents, it.vatPercent) }, address, cmd.paymentToken, customer?.id, cmd.shippingRateId, cmd.discountCode, cmd.giftCardCode, terms?.discountPercent ?: 0, Tender.ACCOUNT.takeIf { cmd.onAccount }).also {
                val total = it.totals.totalOf(it.lines)
                if (total != cmd.expectedTotalCents) throw ConflictException("price_changed: the total is now $total")
                invoicing.checkout(org, checkoutId, cart.currency, total, cmd.billing)
            }
        }
    }

    override suspend fun sell(cmd: PosSaleCommand): CheckoutView {
        val org = cmd.organizationId
        val email = cmd.email?.trim()?.lowercase().orEmpty()
        if (email.isNotEmpty() && (email.length > 254 || !EMAIL.matches(email))) throw InvalidInputException("invalid email")
        if (cmd.tender == Tender.ACCOUNT) throw InvalidInputException("credit sales are made from the store with the customer's account")
        return launch(org, "pos-" + cmd.idempotencyKey, online = false) { checkoutId ->
            val (currency, lines) = counterLines(org, cmd.lines)
            val totals = pricer.charge(PricingRequest(org, currency, lines, null, null, null, cmd.discountCode, email.ifEmpty { null }, cmd.giftCardCode, ships = false))
            val total = totals.totalOf(lines)
            if (total != cmd.expectedTotalCents) throw ConflictException("price_changed: the total is now $total")
            invoicing.checkout(org, checkoutId, currency, total, cmd.billing)
            Purchase(email, currency, lines, SagaAddress("", "", "", "", ""), "", null, totals, cmd.giftCardCode, cmd.tender)
        }
    }

    override suspend fun quote(cmd: PosQuoteCommand): CheckoutQuote {
        val (currency, lines) = counterLines(cmd.organizationId, cmd.lines)
        val quote = pricer.quote(PricingRequest(cmd.organizationId, currency, lines, null, null, null, cmd.discountCode, cmd.email?.trim()?.lowercase()?.ifEmpty { null }, cmd.giftCardCode, ships = false))
        val offer = invoicing.offer(cmd.organizationId, currency, quote.totalCents)
        return quote.copy(invoiceOffered = offer.offered, billingRequired = offer.dataRequired)
    }

    /** Líneas con el precio vigente del catálogo, todas en la misma moneda. */
    private suspend fun counterLines(org: UUID, requested: List<LineRequest>): Pair<String, List<SagaLine>> {
        if (requested.isEmpty() || requested.size > 50 || requested.any { it.quantity !in 1..1000 || it.sku.isBlank() }) throw InvalidInputException("1 to 50 lines are required")
        var currency: String? = null
        val lines = requested.groupBy { it.sku.trim().uppercase() }.map { (sku, same) ->
            val p = catalog.sellable(org, sku) ?: throw ConflictException("product_unavailable: $sku")
            if (currency != null && p.currency != currency) throw ConflictException("currency_mismatch: $sku")
            currency = p.currency
            SagaLine(p.sku, same.sumOf { it.quantity }, p.name, p.unitCents, p.vatPercent)
        }.sortedBy { it.sku }
        return currency!! to lines
    }

    override suspend fun quote(cmd: QuoteCommand): CheckoutQuote {
        val customer = customers.authenticate(cmd.organizationId, cmd.customerToken)
        val cart = carts.snapshot(cmd.organizationId, cmd.cartId, customer?.id)
        val email = customer?.email ?: cmd.customerEmail?.trim()?.lowercase()?.ifEmpty { null }
        val terms = customer?.let { trade.terms(cmd.organizationId, it.id) }
        val quote = pricer.quote(PricingRequest(cmd.organizationId, cart.currency, cart.lines.map { SagaLine(it.sku, it.quantity, it.name, it.unitCents) }, cmd.country?.trim()?.ifEmpty { null }, cmd.city, cmd.shippingRateId, cmd.discountCode, email, cmd.giftCardCode, tradePercent = terms?.discountPercent ?: 0))
        val offer = invoicing.offer(cmd.organizationId, quote.currency, quote.totalCents)
        return quote.copy(
            invoiceOffered = offer.offered, billingRequired = offer.dataRequired,
            creditAvailableCents = terms?.creditAvailableCents?.takeIf { terms.currency == cart.currency }, creditDays = terms?.creditDays ?: 0,
        )
    }

    /** Compra con todos sus importes ya decididos. */
    private class Purchase(val email: String, val currency: String, val lines: List<SagaLine>, val address: SagaAddress, val paymentToken: String, val customerId: UUID?, val totals: SagaTotals, val giftCardCode: String?, val tender: Tender? = null)

    private suspend fun purchase(
        org: UUID, email: String, currency: String, lines: List<SagaLine>, address: SagaAddress, token: String, customerId: UUID?, shippingRateId: UUID?, discountCode: String?, giftCardCode: String?, tradePercent: Int = 0, tender: Tender? = null,
    ): Purchase {
        validate(email, currency, lines.map { LineRequest(it.sku, it.quantity) }, address, token)
        val totals = pricer.charge(PricingRequest(org, currency, lines, address.country, address.city, shippingRateId, discountCode, email, giftCardCode, tradePercent = tradePercent))
        if (tender == null && token.isBlank() && totals.dueOf(lines) > 0) throw InvalidInputException("payment token is required")
        return Purchase(email, currency, lines.sortedBy { it.sku }, address, token, customerId, totals, giftCardCode, tender)
    }

    /** [build] corre en la misma transacción que crea la saga: si algo falla, el carrito no queda bloqueado. */
    private suspend fun launch(org: UUID, key: String, online: Boolean = true, build: suspend (UUID) -> Purchase): CheckoutView {
        if (key.length !in 8..128) throw InvalidInputException("Idempotency-Key must be 8-128 characters")
        val id = UUID.nameUUIDFromBytes("$org|$key".toByteArray())
        // Un reintento del mismo checkout (misma Idempotency-Key) nunca consume cuota ni crea otra saga.
        repo.find(org, id)?.let { return view(it) }
        val e = entitlements.forOrganization(org)
        if (!e.active) throw EntitlementException("subscription is not active")
        e.monthlyOrderLimit?.let { max ->
            val monthStart = clock.instant().atZone(ZoneOffset.UTC).withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS).toInstant()
            if (orders.countSince(org, monthStart) >= max) throw EntitlementException("monthly order limit reached ($max)")
        }
        if (online && !payments.ready(org)) throw ConflictException("payments_not_configured: the store cannot take payments yet")
        val now = clock.instant()
        val (saved, created) = tx.inTransaction {
            val p = build(id)
            p.totals.discountCode?.let { promotions.redeem(org, id, it, p.email) }
            if (p.totals.giftCardCents > 0) giftCards.redeem(org, id, p.giftCardCode!!, p.currency, p.totals.giftCardCents)
            if (p.tender == Tender.ACCOUNT && p.totals.dueOf(p.lines) > 0) trade.charge(org, id, p.customerId!!, p.currency, p.totals.dueOf(p.lines))
            repo.insertIfAbsent(
                SagaState(
                    id = id, organizationId = org, idempotencyKey = key,
                    status = SagaStatus.RUNNING, cursor = 0, attempts = 0, nextAttemptAt = now, failureReason = null, resumeStatus = null,
                    customerEmail = p.email, currency = p.currency, paymentToken = p.paymentToken, address = p.address, lines = p.lines,
                    version = 0, createdAt = now, updatedAt = now, customerId = p.customerId, totals = p.totals, tender = p.tender,
                ),
            )
        }
        if (created) orchestrator.run(saved.id)
        return view(repo.find(org, saved.id)!!)
    }

    override suspend fun get(organizationId: UUID, id: UUID): CheckoutView =
        view(repo.find(organizationId, id) ?: throw NotFoundException("checkout not found"))

    override suspend fun stuck(organizationId: UUID, limit: Int): List<CheckoutView> = repo.stuck(organizationId, limit.coerceIn(1, 200)).map { view(it) }

    override suspend fun history(organizationId: UUID, id: UUID): List<StepLogEntry> {
        repo.find(organizationId, id) ?: throw NotFoundException("checkout not found")
        return repo.history(organizationId, id)
    }

    override suspend fun resume(organizationId: UUID, id: UUID): CheckoutView {
        val s = repo.find(organizationId, id) ?: throw NotFoundException("checkout not found")
        if (s.status != SagaStatus.MANUAL_INTERVENTION) throw ConflictException("checkout is not awaiting manual intervention")
        val next = SagaMachine.resume(s, clock.instant())
        if (!repo.update(next)) throw ConflictException("checkout was modified concurrently; retry")
        orchestrator.run(id)
        return view(repo.find(organizationId, id)!!)
    }

    /** El resultado del cobro llegó después (aviso de la pasarela o una persona lo resolvió): se retoma sin esperar a que alguien pulse "reanudar". */
    override suspend fun onPaymentResolved(organizationId: UUID, ref: UUID) {
        val s = repo.find(organizationId, ref) ?: return
        val next = if (s.status == SagaStatus.MANUAL_INTERVENTION) SagaMachine.resume(s, clock.instant()) else return
        if (repo.update(next)) orchestrator.run(ref)
    }

    /** Recuperación periódica: retoma sagas vencidas (proceso caído) o con backoff cumplido. */
    suspend fun recoverDue(limit: Int): Int {
        val ids = repo.findDue(clock.instant(), limit)
        ids.forEach { orchestrator.run(it) }
        return ids.size
    }

    private suspend fun view(s: SagaState): CheckoutView {
        val showOrder = s.status == SagaStatus.COMPLETED
        val order = if (showOrder) orders.summary(s.organizationId, s.id) else null
        val status = when (s.status) {
            SagaStatus.RUNNING -> "PROCESSING"; SagaStatus.COMPENSATING -> "ROLLING_BACK"; SagaStatus.COMPLETED -> "COMPLETED"
            SagaStatus.COMPENSATED -> "FAILED"; SagaStatus.MANUAL_INTERVENTION -> "UNDER_REVIEW"
        }
        return CheckoutView(s.id, status, if (s.status == SagaStatus.COMPLETED) null else s.failureReason, if (showOrder) order?.id else null, if (showOrder) order?.totalCents else null, if (showOrder) order?.currency else null,
            if (s.status == SagaStatus.RUNNING) payments.redirectUrl(s.organizationId, s.id) else null)
    }

    private fun validate(email: String, currency: String, lines: List<LineRequest>, a: SagaAddress, token: String) {
        if (lines.isEmpty() || lines.size > 50) throw InvalidInputException("1 to 50 lines are required")
        if (lines.any { it.quantity !in 1..1000 || it.sku.isBlank() }) throw InvalidInputException("invalid line")
        if (!EMAIL.matches(email) || email.length > 254) throw InvalidInputException("invalid email")
        if (currency.length != 3 || !currency.all { it in 'A'..'Z' }) throw InvalidInputException("invalid currency")
        if (token.length > 200) throw InvalidInputException("invalid payment token")
        if (listOf(a.recipient, a.line1, a.city, a.postalCode).any { it.isBlank() || it.length > 200 } || a.country.length != 2) throw InvalidInputException("invalid address")
    }

    private companion object { val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") }
}
