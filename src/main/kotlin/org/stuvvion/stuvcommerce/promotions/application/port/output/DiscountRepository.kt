package org.stuvvion.stuvcommerce.promotions.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.promotions.domain.model.Discount

interface DiscountRepository {
    suspend fun list(org: UUID): List<Discount>
    suspend fun find(org: UUID, code: String): Discount?
    /** false si el código ya existe. */
    suspend fun insert(d: Discount): Boolean
    /** No toca los usos. false si el código ya es de otro. */
    suspend fun update(d: Discount): Boolean
    suspend fun usedBy(discountId: UUID, email: String, exceptRef: UUID? = null): Boolean
    /** false si esta compra ya lo había gastado. */
    suspend fun insertRedemption(org: UUID, ref: UUID, discountId: UUID, email: String, now: Instant): Boolean
    /** Suma un uso si queda alguno. Bloquea la fila: los usos simultáneos del mismo código van de uno en uno. */
    suspend fun takeUse(discountId: UUID): Boolean
    /** Borra el uso de esta compra y lo descuenta. */
    suspend fun release(org: UUID, ref: UUID)
}
