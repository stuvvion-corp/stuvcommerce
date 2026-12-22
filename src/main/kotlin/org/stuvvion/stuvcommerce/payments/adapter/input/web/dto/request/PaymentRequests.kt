package org.stuvvion.stuvcommerce.payments.adapter.input.web.dto.request

import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import org.stuvvion.stuvcommerce.payments.application.port.input.NuveiAccountInput
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiEnvironment

/** Credenciales de la cuenta de Nuvei del comercio. `appKey` solo se escribe: nunca se devuelve; se omite para conservar la guardada. */
data class NuveiAccountRequest(
    val environment: NuveiEnvironment,
    @field:NotBlank @field:Size(max = 200) val appCode: String,
    @field:Size(max = 200) val appKey: String? = null,
    @field:NotBlank @field:Size(max = 200) val clientAppCode: String,
    @field:NotBlank @field:Size(max = 200) val clientAppKey: String,
    @field:DecimalMin("0") @field:DecimalMax("99.99") val vatPercent: BigDecimal,
    val enabled: Boolean,
) {
    fun toInput() = NuveiAccountInput(environment, appCode, appKey, clientAppCode, clientAppKey, vatPercent, enabled)
}

/** `transactionId` = id que muestra el panel de Nuvei. Sin él, se declara que el cobro no existe. */
data class ResolvePaymentRequest(@field:Size(max = 64) val transactionId: String? = null)
