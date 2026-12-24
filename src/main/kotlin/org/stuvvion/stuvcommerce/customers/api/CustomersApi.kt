package org.stuvvion.stuvcommerce.customers.api

import java.util.UUID

data class CustomerRef(val id: UUID, val email: String, val name: String)
data class SavedAddress(val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String)

/** Lo que otros contextos necesitan saber del comprador. */
interface CustomersApi {
    /** Comprador de la sesión; null si no se envió token. Un token enviado pero inválido o caducado es un error de autenticación, no "invitado". */
    suspend fun authenticate(organizationId: UUID, token: String?): CustomerRef?
    /** Comprador con cuenta que permite avisos de carrito; null si no. */
    suspend fun reminderContact(organizationId: UUID, customerId: UUID): CustomerRef?
    /** Dirección guardada del comprador; null si no existe o es de otro. */
    suspend fun address(organizationId: UUID, customerId: UUID, addressId: UUID): SavedAddress?
    /** Deja constancia de un comprador invitado. Idempotente; no toca una cuenta existente. */
    suspend fun recordGuest(organizationId: UUID, email: String, name: String)
}
