package org.stuvvion.stuvcommerce.customers.api

import java.util.UUID

/** Condiciones de un cliente de empresa. [creditAvailableCents] null = no compra a crédito. */
data class TradeTerms(val discountPercent: Int, val creditDays: Int, val creditAvailableCents: Long?, val currency: String)

interface TradeApi {
    /** null si es un cliente corriente. */
    suspend fun terms(organizationId: UUID, customerId: UUID): TradeTerms?
    /** Anota una compra a crédito ([ref] = id de la saga). Va en la transacción que la crea; lanza conflicto si no hay cupo. Idempotente. */
    suspend fun charge(organizationId: UUID, ref: UUID, customerId: UUID, currency: String, amountCents: Long)
    /** La compra falló o se reembolsó: deja de deberse. Idempotente. */
    suspend fun release(organizationId: UUID, ref: UUID)
}
