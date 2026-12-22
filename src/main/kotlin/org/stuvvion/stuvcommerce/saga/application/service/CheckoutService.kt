package org.stuvvion.stuvcommerce.saga.application.service

import java.time.Clock
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.UUID
import org.stuvvion.stuvcommerce.carts.api.CartsApi
import org.stuvvion.stuvcommerce.customers.api.CustomersApi
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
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
    private val tx: TransactionRunner,
    private val clock: Clock,
) : StartCheckout, QueryCheckout, ManageSagas, PaymentOutcomeListener {

    override suspend fun start(cmd: CheckoutCommand): CheckoutView {
        validate(cmd)
        return launch(cmd.organizationId, cmd.idempotencyKey) { cmd }
    }

    override suspend fun startFromCart(cmd: CartCheckoutCommand): CheckoutView {
        val org = cmd.organizationId
        val customer = customers.authenticate(org, cmd.customerToken)
        return launch(org, cmd.idempotencyKey) { checkoutId ->
            val email = customer?.email ?: cmd.customerEmail?.trim()?.lowercase() ?: throw InvalidInputException("email is required")
            val address = when {
                cmd.address != null -> cmd.address
                customer != null && cmd.savedAddressId != null -> customers.address(org, customer.id, cmd.savedAddressId)
                    ?.let { SagaAddress(it.recipient, it.line1, it.city, it.postalCode, it.country) } ?: throw NotFoundException("address not found")
                else -> throw InvalidInputException("address is required")
            }
            val cart = carts.beginCheckout(org, cmd.cartId, customer?.id, checkoutId)
            if (cart.subtotalCents != cmd.expectedTotalCents) throw ConflictException("price_changed: the total is now ${cart.subtotalCents}")
            CheckoutCommand(org, cmd.idempotencyKey, email, cart.currency, cart.lines.map { SagaLine(it.sku, it.quantity) }, address, cmd.paymentToken, customer?.id).also(::validate)
        }
    }

    /** [build] corre en la misma transacción que crea la saga: si algo falla, el carrito no queda bloqueado. */
    private suspend fun launch(org: UUID, key: String, build: suspend (UUID) -> CheckoutCommand): CheckoutView {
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
        if (!payments.ready(org)) throw ConflictException("payments_not_configured: the store cannot take payments yet")
        val now = clock.instant()
        val (saved, created) = tx.inTransaction {
            val cmd = build(id)
            repo.insertIfAbsent(
                SagaState(
                    id = id, organizationId = org, idempotencyKey = key,
                    status = SagaStatus.RUNNING, cursor = 0, attempts = 0, nextAttemptAt = now, failureReason = null, resumeStatus = null,
                    customerEmail = cmd.customerEmail, currency = cmd.currency, paymentToken = cmd.paymentToken, address = cmd.address, lines = cmd.lines.groupBy { it.sku }
                        .map { (sku, l) -> SagaLine(sku, l.sumOf { it.quantity }) }.sortedBy { it.sku },
                    version = 0, createdAt = now, updatedAt = now, customerId = cmd.customerId,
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
        return CheckoutView(s.id, status, if (s.status == SagaStatus.COMPLETED) null else s.failureReason, if (showOrder) order?.id else null, if (showOrder) order?.totalCents else null, if (showOrder) order?.currency else null)
    }

    private fun validate(c: CheckoutCommand) {
        if (c.lines.isEmpty() || c.lines.size > 50) throw InvalidInputException("1 to 50 lines are required")
        if (c.lines.any { it.quantity !in 1..1000 || it.sku.isBlank() }) throw InvalidInputException("invalid line")
        if (!EMAIL.matches(c.customerEmail) || c.customerEmail.length > 254) throw InvalidInputException("invalid email")
        if (c.currency.length != 3 || !c.currency.all { it in 'A'..'Z' }) throw InvalidInputException("invalid currency")
        if (c.paymentToken.isBlank() || c.paymentToken.length > 200) throw InvalidInputException("payment token is required")
        val a = c.address
        if (listOf(a.recipient, a.line1, a.city, a.postalCode).any { it.isBlank() || it.length > 200 } || a.country.length != 2) throw InvalidInputException("invalid address")
    }

    private companion object { val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") }
}
