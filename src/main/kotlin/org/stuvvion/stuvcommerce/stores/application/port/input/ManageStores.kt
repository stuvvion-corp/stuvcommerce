package org.stuvvion.stuvcommerce.stores.application.port.input

import java.util.UUID
import org.stuvvion.stuvcommerce.stores.domain.model.Store

data class NewStore(val code: String, val name: String, val defaultCurrency: String, val defaultLocale: String, val timezone: String)
data class StoreChanges(val name: String?, val defaultCurrency: String?, val defaultLocale: String?, val timezone: String?, val active: Boolean?, val displayRates: Map<String, java.math.BigDecimal>? = null)

interface ManageStores {
    suspend fun create(organizationId: UUID, input: NewStore): Store
    suspend fun update(organizationId: UUID, id: UUID, changes: StoreChanges): Store
    suspend fun get(organizationId: UUID, id: UUID): Store
    suspend fun list(organizationId: UUID): List<Store>
}
