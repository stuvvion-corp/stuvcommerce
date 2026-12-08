package org.stuvvion.stuvcommerce.storefront.domain.model

import java.time.Instant
import java.util.UUID

data class StoreKey(val id: UUID, val organizationId: UUID, val label: String, val keyHash: String, val createdAt: Instant, val revokedAt: Instant?)
