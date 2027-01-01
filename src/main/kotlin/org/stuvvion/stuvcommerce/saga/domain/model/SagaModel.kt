package org.stuvvion.stuvcommerce.saga.domain.model

import org.stuvvion.stuvcommerce.shared.domain.spreadDiscount
import org.stuvvion.stuvcommerce.shared.domain.TaxedAmount
import org.stuvvion.stuvcommerce.shared.domain.Tender
import java.time.Duration
import java.time.Instant
import java.util.UUID

enum class SagaStatus { RUNNING, COMPENSATING, COMPLETED, COMPENSATED, MANUAL_INTERVENTION;
    val terminal get() = this == COMPLETED || this == COMPENSATED
}

/** Orden = orden de ejecución. La compensación recorre la lista al revés. */
enum class SagaStep { RESERVE_STOCK, CREATE_ORDER, CHARGE_PAYMENT, CREATE_SHIPMENT, FINALIZE }

/** Nombre y precio quedan congelados al iniciar la compra: lo que se cobra es lo que el comprador vio. */
data class SagaLine(val sku: String, val quantity: Int, val name: String, val unitCents: Long, val vatPercent: Int? = null)

data class SagaTotals(val discountCents: Long, val discountCode: String?, val shippingCents: Long, val shippingMethod: String?, val giftCardCents: Long = 0) {
    fun totalOf(lines: List<SagaLine>): Long = lines.sumOf { Math.multiplyExact(it.unitCents, it.quantity.toLong()) } - discountCents + shippingCents

    /** Lo que queda por cobrar después de la tarjeta regalo, que es una forma de pago y no rebaja la venta. */
    fun dueOf(lines: List<SagaLine>): Long = totalOf(lines) - giftCardCents

    /** La parte de [dueOf] por tarifa de IVA, repartiendo la tarjeta regalo en proporción. */
    fun taxedDue(lines: List<SagaLine>): List<TaxedAmount> {
        val all = taxed(lines)
        val paid = spreadDiscount(giftCardCents, all.map { it.grossCents })
        return all.mapIndexed { i, t -> t.copy(grossCents = t.grossCents - paid[i]) }
    }

    /** Lo que se vende, separado por tarifa de IVA; el envío va con la de la tienda. */
    fun taxed(lines: List<SagaLine>): List<TaxedAmount> {
        val amounts = lines.map { Math.multiplyExact(it.unitCents, it.quantity.toLong()) }
        val discounts = spreadDiscount(discountCents, amounts)
        val goods = lines.mapIndexed { i, l -> TaxedAmount(l.vatPercent, amounts[i] - discounts[i]) }
        return if (shippingCents > 0) goods + TaxedAmount(null, shippingCents) else goods
    }
    companion object { val NONE = SagaTotals(0, null, 0, null) }
}
data class SagaAddress(val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String)

data class SagaState(
    val id: UUID,
    val organizationId: UUID,
    val idempotencyKey: String,
    val status: SagaStatus,
    /** RUNNING: pasos ya hechos (siguiente = steps[cursor]). COMPENSATING: pasos pendientes de compensar (siguiente = steps[cursor-1]). */
    val cursor: Int,
    val attempts: Int,
    val nextAttemptAt: Instant,
    val failureReason: String?,
    val resumeStatus: SagaStatus?,
    val customerEmail: String,
    val currency: String,
    val paymentToken: String?,
    val address: SagaAddress,
    val lines: List<SagaLine>,
    val version: Long,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Comprador con sesión iniciada; null si compró como invitado. */
    val customerId: UUID? = null,
    val totals: SagaTotals = SagaTotals.NONE,
    /** Venta de mostrador: cómo se cobró. */
    val tender: Tender? = null,
)

sealed interface StepResult {
    data object Done : StepResult
    /** Fallo transitorio: se reintenta con backoff. */
    data class Retry(val reason: String) : StepResult
    /** Se espera a una persona (el comprador pagando): se vuelve a mirar sin gastar reintentos. */
    data class Wait(val reason: String) : StepResult
    /** Fallo de negocio definitivo: la saga pasa a compensar. */
    data class Fail(val reason: String) : StepResult
}

data class RetryPolicy(val maxAttempts: Int, val base: Duration, val cap: Duration) {
    fun delay(attempt: Int): Duration {
        val factor = 1L shl (attempt - 1).coerceIn(0, 20)
        return minOf(cap, base.multipliedBy(factor))
    }
}

/**
 * Máquina de estados PURA de la saga (sin E/S, sin reloj propio): todas las transiciones son funciones testeables.
 * Compensar NO es deshacer una transacción: cada paso aplicado tiene una acción inversa de negocio (liberar stock, cancelar pedido, reembolsar…).
 */
object SagaMachine {
    private val WAIT: Duration = Duration.ofSeconds(10)

    val steps: List<SagaStep> = SagaStep.entries

    fun forwardDone(s: SagaState, now: Instant, lease: Duration): SagaState {
        val done = steps[s.cursor]
        val next = s.cursor + 1
        val finished = next == steps.size
        return s.copy(
            cursor = next, attempts = 0, status = if (finished) SagaStatus.COMPLETED else SagaStatus.RUNNING, failureReason = null,
            paymentToken = if (finished || done == SagaStep.CHARGE_PAYMENT) null else s.paymentToken, // el token no se conserva más de lo necesario
            nextAttemptAt = if (finished) now else now.plus(lease), updatedAt = now,
        )
    }

    /** Fallo de negocio en `steps[cursor]`: se compensa desde ese paso (incluido, por si dejó efectos parciales) hacia atrás. Compensar es idempotente y tolera "nada que deshacer". */
    fun forwardFailed(s: SagaState, reason: String, now: Instant, lease: Duration): SagaState =
        s.copy(status = SagaStatus.COMPENSATING, cursor = s.cursor + 1, attempts = 0, failureReason = reason.take(300), nextAttemptAt = now.plus(lease), updatedAt = now)

    fun compensationDone(s: SagaState, now: Instant, lease: Duration): SagaState {
        val next = s.cursor - 1
        return if (next == 0) s.copy(cursor = 0, status = SagaStatus.COMPENSATED, attempts = 0, paymentToken = null, nextAttemptAt = now, updatedAt = now)
        else s.copy(cursor = next, attempts = 0, nextAttemptAt = now.plus(lease), updatedAt = now)
    }

    fun wait(s: SagaState, reason: String, now: Instant): SagaState =
        s.copy(attempts = 0, failureReason = reason, nextAttemptAt = now.plus(WAIT), updatedAt = now)

    /** Reintento con backoff exponencial; agotado el máximo la saga NO se abandona ni se da por buena: queda en MANUAL_INTERVENTION. */
    fun retry(s: SagaState, reason: String, now: Instant, policy: RetryPolicy): SagaState {
        val attempts = s.attempts + 1
        return if (attempts >= policy.maxAttempts)
            s.copy(status = SagaStatus.MANUAL_INTERVENTION, resumeStatus = s.status, attempts = attempts, failureReason = reason.take(300), nextAttemptAt = now, updatedAt = now)
        else s.copy(attempts = attempts, failureReason = reason.take(300), nextAttemptAt = now.plus(policy.delay(attempts)), updatedAt = now)
    }

    /** Operador resuelve la causa y reanuda en la misma dirección en la que se quedó. */
    fun resume(s: SagaState, now: Instant): SagaState {
        require(s.status == SagaStatus.MANUAL_INTERVENTION && s.resumeStatus != null) { "saga is not awaiting manual intervention" }
        return s.copy(status = s.resumeStatus, resumeStatus = null, attempts = 0, nextAttemptAt = now, updatedAt = now)
    }
}
