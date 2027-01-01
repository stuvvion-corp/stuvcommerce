package org.stuvvion.stuvcommerce.payments.application.port.output

import org.stuvvion.stuvcommerce.shared.domain.TaxedAmount
import java.util.UUID
import org.stuvvion.stuvcommerce.payments.domain.model.GatewayTransaction

/** `paymentId` identifica el intento en la pasarela. `token` es opaco: los datos de tarjeta NUNCA llegan aquí. */
data class GatewayCharge(val organizationId: UUID, val paymentId: UUID, val amountCents: Long, val currency: String, val token: String, val customerEmail: String, /** Vacío = todo a la tarifa de la tienda. */ val taxed: List<TaxedAmount> = emptyList())

/** Puerto hacia la pasarela real. */
interface PaymentGateway {
    /** ¿La organización puede cobrar con esta pasarela? */
    suspend fun ready(organizationId: UUID): Boolean
    suspend fun capture(charge: GatewayCharge): GatewayOutcome
    /** Estado real de una transacción; null si no se pudo consultar o no existe. */
    suspend fun transaction(organizationId: UUID, gatewayRef: String): GatewayTransaction?
    suspend fun refund(organizationId: UUID, gatewayRef: String): GatewayRefundOutcome
    /** Deja de admitir el pago de una compra con redirección que el comprador no terminó. */
    suspend fun abandon(organizationId: UUID, gatewayRef: String) {}
}

sealed interface GatewayOutcome {
    /** El comprador paga en [url] y vuelve; el resultado se consulta con [gatewayRef]. */
    data class Redirect(val gatewayRef: String, val url: String) : GatewayOutcome
    data class Captured(val gatewayRef: String) : GatewayOutcome
    data class Declined(val reason: String, val gatewayRef: String? = null) : GatewayOutcome
    /** Con certeza no se procesó (no hubo conexión): se puede reenviar. */
    data class NotProcessed(val reason: String) : GatewayOutcome
    /** Respuesta perdida, ambigua o en revisión: puede haberse cobrado. */
    data class Unknown(val reason: String, val gatewayRef: String? = null) : GatewayOutcome
}

sealed interface GatewayRefundOutcome {
    data object Refunded : GatewayRefundOutcome
    data class Unavailable(val reason: String) : GatewayRefundOutcome
}
