package org.stuvvion.stuvcommerce.catalog.domain.model

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.Cents
import org.stuvvion.stuvcommerce.shared.domain.Currency

data class Product(
    val id: UUID,
    val organizationId: UUID,
    val sku: String,
    val name: String,
    val price: Cents,
    val currency: Currency,
    val active: Boolean,
    val createdAt: Instant,
)
