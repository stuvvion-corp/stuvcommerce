package org.stuvvion.stuvcommerce.customers.application.port.output

import java.time.Instant
import java.util.UUID
import org.stuvvion.stuvcommerce.customers.domain.model.Customer
import org.stuvvion.stuvcommerce.customers.domain.model.CustomerAddress
import org.stuvvion.stuvcommerce.customers.domain.model.CustomerCredential
import org.stuvvion.stuvcommerce.customers.domain.model.PasswordReset

interface CustomerRepository {
    /** Crea la cuenta o activa la de un invitado con ese correo. null si el correo ya tiene cuenta. */
    suspend fun register(org: UUID, email: String, name: String, phone: String?, passwordHash: String, now: Instant): Customer?
    suspend fun insertGuestIfAbsent(org: UUID, email: String, name: String, now: Instant)
    suspend fun credential(org: UUID, email: String): CustomerCredential?
    /** Suma un fallo de forma atómica; al llegar a [maxAttempts] bloquea hasta [lockedUntil] y reinicia la cuenta. */
    suspend fun recordFailure(org: UUID, id: UUID, maxAttempts: Int, lockedUntil: Instant)
    suspend fun clearFailures(org: UUID, id: UUID)
    suspend fun find(org: UUID, id: UUID): Customer?
    suspend fun list(org: UUID, limit: Int, before: Instant?, query: String?): List<Customer>
    suspend fun update(customer: Customer, now: Instant)
    suspend fun erase(org: UUID, id: UUID, now: Instant): Boolean

    suspend fun openSession(org: UUID, customerId: UUID, tokenHash: String, now: Instant, expiresAt: Instant)
    suspend fun findBySession(org: UUID, tokenHash: String, now: Instant): Customer?
    suspend fun revokeSession(org: UUID, tokenHash: String, now: Instant)

    suspend fun setCartReminders(org: UUID, id: UUID, enabled: Boolean, now: Instant)

    suspend fun passwordReset(org: UUID, customerId: UUID): PasswordReset?
    /** Sustituye el código anterior. */
    suspend fun savePasswordReset(org: UUID, reset: PasswordReset)
    /** Cuenta un intento; false si ya no quedan o el código caducó. */
    suspend fun useResetAttempt(org: UUID, customerId: UUID, maxAttempts: Int, now: Instant): Boolean
    /** Gasta el código: false si otra petición ya lo usó. */
    suspend fun consumePasswordReset(org: UUID, customerId: UUID, codeHash: String): Boolean
    /** Guarda la contraseña nueva, quita el bloqueo y cierra todas las sesiones. */
    suspend fun changePassword(org: UUID, customerId: UUID, passwordHash: String, now: Instant)

    suspend fun addresses(org: UUID, customerId: UUID): List<CustomerAddress>
    suspend fun saveAddress(org: UUID, customerId: UUID, address: CustomerAddress, now: Instant): Boolean
    suspend fun clearDefault(org: UUID, customerId: UUID)
    suspend fun deleteAddress(org: UUID, customerId: UUID, id: UUID): Boolean
}

/** Hash lento de contraseñas. Las implementaciones no bloquean el hilo reactivo. */
interface PasswordHasher {
    suspend fun hash(password: String): String
    suspend fun matches(password: String, hash: String): Boolean
}
