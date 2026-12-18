package org.stuvvion.stuvcommerce.stores.application.port.output

import java.util.UUID
import org.stuvvion.stuvcommerce.stores.domain.model.Store

interface StoreRepository {
    /** false si el código ya existe en la organización (lo garantiza la restricción única, no un "check then insert"). */
    suspend fun insert(s: Store): Boolean
    suspend fun update(s: Store)
    suspend fun find(organizationId: UUID, id: UUID): Store?
    suspend fun list(organizationId: UUID): List<Store>
    suspend fun count(organizationId: UUID): Long
}
