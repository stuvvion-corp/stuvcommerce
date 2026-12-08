package org.stuvvion.stuvcommerce.catalog.application.port.output

import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.domain.model.Product

interface ProductRepository {
    /** false si ya existe (org, sku): la unicidad la garantiza la BD, no un "check then insert". */
    suspend fun insert(p: Product): Boolean
    suspend fun update(p: Product)
    suspend fun find(organizationId: UUID, sku: String): Product?
    suspend fun list(organizationId: UUID, limit: Int, afterSku: String?, activeOnly: Boolean = false): List<Product>
    suspend fun count(organizationId: UUID): Long
}
