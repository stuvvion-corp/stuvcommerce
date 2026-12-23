package org.stuvvion.stuvcommerce.promotions.api

import java.util.UUID

/** Por qué un código no se aplica. */
enum class DiscountIssue { UNKNOWN, NOT_ACTIVE, EXPIRED, BELOW_MINIMUM, USED_UP, ALREADY_USED, CURRENCY_MISMATCH }

sealed interface DiscountResult {
    data class Applied(val code: String, val discountCents: Long, val freeShipping: Boolean) : DiscountResult
    data class Rejected(val issue: DiscountIssue) : DiscountResult
}

interface PromotionsApi {
    /** Calcula el descuento sin gastarlo. [customerEmail] permite comprobar los códigos de un solo uso por cliente. */
    suspend fun evaluate(organizationId: UUID, code: String, currency: String, subtotalCents: Long, customerEmail: String?): DiscountResult
    /** Gasta un uso para esta compra ([ref] = id de la saga). Debe llamarse en la transacción que la crea; lanza conflicto si ya no quedan usos. Idempotente. */
    suspend fun redeem(organizationId: UUID, ref: UUID, code: String, customerEmail: String)
    /** La compra falló: devuelve el uso. Idempotente. */
    suspend fun release(organizationId: UUID, ref: UUID)
}
