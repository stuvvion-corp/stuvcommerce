package org.stuvvion.stuvcommerce.catalog.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.domain.model.Product

interface ManageCatalog {
    suspend fun create(organizationId: UUID, sku: String, name: String, priceCents: Long, currency: String): Product
    suspend fun update(organizationId: UUID, sku: String, name: String?, priceCents: Long?, active: Boolean?): Product
    suspend fun get(organizationId: UUID, sku: String): Product
    suspend fun list(organizationId: UUID, limit: Int, afterSku: String?): List<Product>
}
