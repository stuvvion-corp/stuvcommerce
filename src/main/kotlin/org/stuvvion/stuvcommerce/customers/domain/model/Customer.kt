package org.stuvvion.stuvcommerce.customers.domain.model

import java.time.Instant
import java.util.UUID

data class Customer(
    val id: UUID, val organizationId: UUID, val email: String, val name: String, val phone: String?,
    /** false = compró como invitado y no tiene contraseña. */
    val hasAccount: Boolean, val createdAt: Instant,
    /** Permiso del comprador para recibir el aviso de carrito abandonado. */
    val cartReminders: Boolean = false,
)

data class CustomerAddress(
    val id: UUID, val label: String, val recipient: String, val line1: String, val city: String, val postalCode: String, val country: String, val isDefault: Boolean,
)

/** Credencial y estado de bloqueo; se mantiene aparte de [Customer] para que el hash nunca llegue a una respuesta. */
data class CustomerCredential(val customer: Customer, val passwordHash: String, val failedAttempts: Int, val lockedUntil: Instant?)

/** Código de recuperación pendiente; solo se guarda su hash. */
data class PasswordReset(val customerId: UUID, val codeHash: String, val attempts: Int, val expiresAt: Instant, val createdAt: Instant)
