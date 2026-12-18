package org.stuvvion.stuvcommerce.outbox.api

import java.util.UUID

object EventTypes {
    const val CHECKOUT_COMPLETED = "checkout.completed"
    const val CHECKOUT_FAILED = "checkout.failed"
    const val CHECKOUT_STUCK = "checkout.stuck"
    const val STORE_CREATED = "store.created"
    const val STORE_UPDATED = "store.updated"
}

interface OutboxApi {
    /** Debe llamarse DENTRO de la transacción que cambia el estado: así el evento existe si y solo si el cambio se confirmó. */
    suspend fun append(organizationId: UUID, aggregateId: UUID, type: String, payload: String)
}
