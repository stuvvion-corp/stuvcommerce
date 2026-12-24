package org.stuvvion.stuvcommerce.customers.application.port.input

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.customers.domain.model.Customer
import org.stuvvion.stuvcommerce.customers.domain.model.CustomerAddress

data class CustomerSession(val customer: Customer, val token: String, val expiresAt: Instant)
data class AddressInput(val label: String, val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String, val isDefault: Boolean)
data class CustomerDetail(val customer: Customer, val addresses: List<CustomerAddress>)

/** Cuenta del comprador en la tienda. */
interface CustomerAccount {
    suspend fun register(organizationId: UUID, email: String, name: String, phone: String?, password: String, cartReminders: Boolean = false): CustomerSession
    /** Envía un código al correo si tiene cuenta. No dice si la tiene. */
    suspend fun requestPasswordReset(organizationId: UUID, email: String)
    /** Cambia la contraseña con el código, cierra las sesiones anteriores y abre una nueva. */
    suspend fun resetPassword(organizationId: UUID, email: String, code: String, password: String): CustomerSession
    suspend fun signIn(organizationId: UUID, email: String, password: String): CustomerSession
    suspend fun signOut(organizationId: UUID, token: String?)
    suspend fun profile(organizationId: UUID, token: String?): Customer
    suspend fun updateProfile(organizationId: UUID, token: String?, name: String?, phone: String?, cartReminders: Boolean? = null): Customer
    suspend fun addresses(organizationId: UUID, token: String?): List<CustomerAddress>
    suspend fun addAddress(organizationId: UUID, token: String?, input: AddressInput): CustomerAddress
    suspend fun updateAddress(organizationId: UUID, token: String?, id: UUID, input: AddressInput): CustomerAddress
    suspend fun removeAddress(organizationId: UUID, token: String?, id: UUID)
}

/** Clientes vistos por el comercio. */
interface ManageCustomers {
    suspend fun list(organizationId: UUID, limit: Int, before: Instant?, query: String?): List<Customer>
    suspend fun get(organizationId: UUID, id: UUID): CustomerDetail
    suspend fun update(organizationId: UUID, id: UUID, name: String?, phone: String?): Customer
    /** Supresión de datos personales: borra direcciones y sesiones y deja el registro anónimo. Los pedidos se conservan. */
    suspend fun erase(organizationId: UUID, id: UUID)
}
