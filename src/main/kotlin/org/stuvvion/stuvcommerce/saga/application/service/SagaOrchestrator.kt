package org.stuvvion.stuvcommerce.saga.application.service

import java.time.Clock
import java.time.Duration
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.stuvvion.stuvcommerce.outbox.api.EventTypes
import org.stuvvion.stuvcommerce.outbox.api.OutboxApi
import org.stuvvion.stuvcommerce.saga.application.port.output.SagaRepository
import org.stuvvion.stuvcommerce.saga.application.port.output.SagaStepHandler
import org.stuvvion.stuvcommerce.saga.domain.model.RetryPolicy
import org.stuvvion.stuvcommerce.saga.domain.model.SagaMachine
import org.stuvvion.stuvcommerce.saga.domain.model.SagaState
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStatus
import org.stuvvion.stuvcommerce.saga.domain.model.StepResult
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner

/**
 * Orquestador central (orquestación, no coreografía): conoce el orden y decide cuándo compensar.
 * Cada transición (estado + registro de auditoría + evento de outbox si es terminal) se confirma en UNA transacción local.
 * Si el proceso muere entre pasos, el arrendamiento vence y [SagaRecovery] la reanuda desde el último estado confirmado.
 */
class SagaOrchestrator(
    private val repo: SagaRepository,
    handlers: List<SagaStepHandler>,
    private val outbox: OutboxApi,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val policy: RetryPolicy,
    private val lease: Duration,
) {
    private val byStep = handlers.associateBy { it.step }

    init { require(SagaMachine.steps.all { it in byStep }) { "every saga step needs a handler" } }

    /** Avanza la saga hasta terminarla, esperar un reintento o perder el arrendamiento. Seguro de llamar varias veces y desde varias instancias. */
    suspend fun run(sagaId: UUID) {
        var s = repo.claim(sagaId, clock.instant(), clock.instant().plus(lease)) ?: return
        while (s.status == SagaStatus.RUNNING || s.status == SagaStatus.COMPENSATING) {
            val forward = s.status == SagaStatus.RUNNING
            val step = SagaMachine.steps[if (forward) s.cursor else s.cursor - 1]
            val handler = byStep.getValue(step)
            val result = try {
                if (forward) handler.execute(s) else handler.compensate(s)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                StepResult.Retry(e.javaClass.simpleName) // solo el tipo: nunca mensajes con datos del cliente
            }
            val now = clock.instant()
            val next = when (result) {
                is StepResult.Done -> if (forward) SagaMachine.forwardDone(s, now, lease) else SagaMachine.compensationDone(s, now, lease)
                is StepResult.Retry -> SagaMachine.retry(s, result.reason, now, policy)
                is StepResult.Wait -> SagaMachine.wait(s, result.reason, now)
                // Una compensación nunca "falla definitivamente": se insiste hasta resolverla o escalarla a una persona.
                is StepResult.Fail -> if (forward) SagaMachine.forwardFailed(s, result.reason, now, lease) else SagaMachine.retry(s, result.reason, now, policy)
            }
            val outcome = when (result) { is StepResult.Done -> "DONE"; is StepResult.Retry -> "RETRY"; is StepResult.Wait -> "RETRY"; is StepResult.Fail -> "FAILED" }
            val detail = when (result) { is StepResult.Retry -> result.reason; is StepResult.Wait -> result.reason; is StepResult.Fail -> result.reason; else -> null }
            val saved = tx.inTransaction {
                val ok = repo.update(next)
                if (ok) {
                    // Mientras se espera al comprador se mira cada pocos segundos: se anota solo la primera vez.
                    if (result !is StepResult.Wait || s.failureReason != result.reason) repo.appendLog(s.id, step.name, if (forward) "FORWARD" else "COMPENSATE", outcome, detail?.take(300), now)
                    terminalEvent(next)?.let { (type, payload) -> outbox.append(next.organizationId, next.id, type, payload) }
                }
                ok
            }
            if (!saved) return                       // otra instancia tomó la saga
            s = next.copy(version = s.version + 1)
            // Reintento (o compensación que insiste): se espera el backoff; la recuperación periódica la retomará.
            if (result is StepResult.Retry || result is StepResult.Wait || (result is StepResult.Fail && !forward)) return
        }
    }

    private fun terminalEvent(s: SagaState): Pair<String, String>? {
        val type = when (s.status) {
            SagaStatus.COMPLETED -> EventTypes.CHECKOUT_COMPLETED
            SagaStatus.COMPENSATED -> EventTypes.CHECKOUT_FAILED
            SagaStatus.MANUAL_INTERVENTION -> EventTypes.CHECKOUT_STUCK
            else -> return null
        }
        // Sin datos personales en el evento: solo identificadores y el motivo técnico.
        val payload = buildJsonObject {
            put("sagaId", s.id.toString()); put("organizationId", s.organizationId.toString()); put("status", s.status.name)
            s.failureReason?.let { put("reason", it) }
        }.toString()
        return type to payload
    }
}
