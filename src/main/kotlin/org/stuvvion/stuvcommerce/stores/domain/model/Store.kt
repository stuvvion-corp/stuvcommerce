package org.stuvvion.stuvcommerce.stores.domain.model

import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.Currency

enum class StoreStatus { ACTIVE, INACTIVE }

/**
 * Tienda de una organización (Documento Maestro §3.3). Es la unidad de publicación: dominio, moneda, idioma y zona horaria propios.
 * No es la organización (tenant) ni un canal de venta.
 */
data class Store(
    val id: UUID,
    val organizationId: UUID,
    val code: String,
    val name: String,
    val status: StoreStatus,
    val defaultCurrency: Currency,
    val defaultLocale: String,
    val timezone: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Unidades de cada moneda por una de [defaultCurrency]: solo para mostrar precios orientativos. */
    val displayRates: Map<String, BigDecimal> = emptyMap(),
) {
    val active: Boolean get() = status == StoreStatus.ACTIVE
}
