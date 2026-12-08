package org.stuvvion.stuvcommerce.saga.application.port.output

import org.stuvvion.stuvcommerce.saga.domain.model.SagaState
import org.stuvvion.stuvcommerce.saga.domain.model.SagaStep
import org.stuvvion.stuvcommerce.saga.domain.model.StepResult

/** Un paso = una transacción local en UN contexto + su acción inversa. Ambas DEBEN ser idempotentes. */
interface SagaStepHandler {
    val step: SagaStep
    suspend fun execute(saga: SagaState): StepResult
    suspend fun compensate(saga: SagaState): StepResult
}
