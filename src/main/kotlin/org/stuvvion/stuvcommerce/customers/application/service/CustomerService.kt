package org.stuvvion.stuvcommerce.customers.application.service

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import org.stuvvion.stuvcommerce.shared.domain.UnavailableException
import org.stuvvion.stuvcommerce.notifications.api.NotificationsApi
import org.stuvvion.stuvcommerce.customers.domain.model.PasswordReset
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.UUID
import org.stuvvion.stuvcommerce.customers.api.CustomerRef
import org.stuvvion.stuvcommerce.customers.api.CustomersApi
import org.stuvvion.stuvcommerce.customers.api.SavedAddress
import org.stuvvion.stuvcommerce.customers.application.port.input.AddressInput
import org.stuvvion.stuvcommerce.customers.application.port.input.CustomerAccount
import org.stuvvion.stuvcommerce.customers.application.port.input.CustomerDetail
import org.stuvvion.stuvcommerce.customers.application.port.input.CustomerSession
import org.stuvvion.stuvcommerce.customers.application.port.input.ManageCustomers
import org.stuvvion.stuvcommerce.customers.application.port.output.CustomerRepository
import org.stuvvion.stuvcommerce.customers.application.port.output.PasswordHasher
import org.stuvvion.stuvcommerce.customers.domain.model.Customer
import org.stuvvion.stuvcommerce.customers.domain.model.CustomerAddress
import org.stuvvion.stuvcommerce.shared.application.port.output.TransactionRunner
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shared.domain.UnauthenticatedException

class CustomerService(
    private val repo: CustomerRepository,
    private val hasher: PasswordHasher,
    private val tx: TransactionRunner,
    private val clock: Clock,
    private val notifications: NotificationsApi,
    private val random: SecureRandom = SecureRandom(),
) : CustomerAccount, ManageCustomers, CustomersApi {

    override suspend fun register(organizationId: UUID, email: String, name: String, phone: String?, password: String, cartReminders: Boolean): CustomerSession {
        val mail = email(email)
        val cleanName = name(name)
        val cleanPhone = phone(phone)
        password(password)
        val customer = repo.register(organizationId, mail, cleanName, cleanPhone, hasher.hash(password), clock.instant())
            ?: throw ConflictException("email already registered")
        if (cartReminders) repo.setCartReminders(organizationId, customer.id, true, clock.instant())
        return openSession(organizationId, customer.copy(cartReminders = cartReminders))
    }

    /** La respuesta es la misma si el correo no existe, la contraseña falla o la cuenta está bloqueada: no revela qué correos tienen cuenta. */
    override suspend fun signIn(organizationId: UUID, email: String, password: String): CustomerSession {
        val c = repo.credential(organizationId, email.trim().lowercase())
        val matches = password.toByteArray().size <= MAX_PASSWORD_BYTES && hasher.matches(password, c?.passwordHash ?: NO_ACCOUNT_HASH)
        val now = clock.instant()
        val locked = c?.lockedUntil?.isAfter(now) == true
        if (c == null || locked || !matches) {
            if (c != null && !locked) repo.recordFailure(organizationId, c.customer.id, MAX_ATTEMPTS, now.plus(LOCK))
            throw UnauthenticatedException("wrong email or password, or too many attempts")
        }
        repo.clearFailures(organizationId, c.customer.id)
        return openSession(organizationId, c.customer)
    }

    override suspend fun requestPasswordReset(organizationId: UUID, email: String) {
        // La misma respuesta para cualquier correo: sin proveedor de correo, 503 para todos.
        if (!notifications.available) throw UnavailableException("this store cannot send email")
        val customer = repo.credential(organizationId, email.trim().lowercase())?.customer ?: return
        val now = clock.instant()
        tx.inTransaction {
            val previous = repo.passwordReset(organizationId, customer.id)
            if (previous != null && previous.createdAt.plus(RESET_COOLDOWN).isAfter(now)) return@inTransaction
            val code = String(CharArray(CODE_LENGTH) { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] })
            repo.savePasswordReset(organizationId, PasswordReset(customer.id, hash(code), 0, now.plus(RESET_TTL), now))
            notifications.passwordReset(organizationId, customer.email, code)
        }
    }

    /** Correo sin cuenta, código equivocado, gastado o caducado: la misma respuesta. */
    override suspend fun resetPassword(organizationId: UUID, email: String, code: String, password: String): CustomerSession {
        password(password)
        val invalid = InvalidInputException("invalid or expired code")
        val customer = repo.credential(organizationId, email.trim().lowercase())?.customer ?: throw invalid
        // Fuera de la transacción: el intento cuenta aunque el código falle.
        if (!repo.useResetAttempt(organizationId, customer.id, MAX_ATTEMPTS, clock.instant())) throw invalid
        val codeHash = hash(code.trim().uppercase())
        if (repo.passwordReset(organizationId, customer.id)?.codeHash != codeHash) throw invalid
        val passwordHash = hasher.hash(password)
        return tx.inTransaction {
            if (!repo.consumePasswordReset(organizationId, customer.id, codeHash)) throw invalid
            repo.changePassword(organizationId, customer.id, passwordHash, clock.instant())
            openSession(organizationId, customer)
        }
    }

    override suspend fun signOut(organizationId: UUID, token: String?) {
        if (token != null) repo.revokeSession(organizationId, hash(token), clock.instant())
    }

    override suspend fun profile(organizationId: UUID, token: String?): Customer = require(organizationId, token)

    override suspend fun updateProfile(organizationId: UUID, token: String?, name: String?, phone: String?, cartReminders: Boolean?): Customer {
        val next = change(require(organizationId, token), name, phone)
        if (cartReminders == null || cartReminders == next.cartReminders) return next
        repo.setCartReminders(organizationId, next.id, cartReminders, clock.instant())
        return next.copy(cartReminders = cartReminders)
    }

    override suspend fun addresses(organizationId: UUID, token: String?): List<CustomerAddress> =
        repo.addresses(organizationId, require(organizationId, token).id)

    override suspend fun addAddress(organizationId: UUID, token: String?, input: AddressInput): CustomerAddress {
        val customer = require(organizationId, token)
        val existing = repo.addresses(organizationId, customer.id)
        if (existing.size >= MAX_ADDRESSES) throw ConflictException("address limit reached ($MAX_ADDRESSES)")
        return save(organizationId, customer.id, address(UUID.randomUUID(), input, input.isDefault || existing.isEmpty()))
    }

    override suspend fun updateAddress(organizationId: UUID, token: String?, id: UUID, input: AddressInput): CustomerAddress {
        val customer = require(organizationId, token)
        if (repo.addresses(organizationId, customer.id).none { it.id == id }) throw NotFoundException("address not found")
        return save(organizationId, customer.id, address(id, input, input.isDefault))
    }

    override suspend fun removeAddress(organizationId: UUID, token: String?, id: UUID) {
        if (!repo.deleteAddress(organizationId, require(organizationId, token).id, id)) throw NotFoundException("address not found")
    }

    override suspend fun list(organizationId: UUID, limit: Int, before: Instant?, query: String?): List<Customer> =
        repo.list(organizationId, limit.coerceIn(1, 200), before, query?.trim()?.lowercase()?.take(100)?.ifEmpty { null })

    override suspend fun get(organizationId: UUID, id: UUID): CustomerDetail {
        val c = repo.find(organizationId, id) ?: throw NotFoundException("customer not found")
        return CustomerDetail(c, repo.addresses(organizationId, id))
    }

    override suspend fun update(organizationId: UUID, id: UUID, name: String?, phone: String?): Customer =
        change(repo.find(organizationId, id) ?: throw NotFoundException("customer not found"), name, phone)

    override suspend fun erase(organizationId: UUID, id: UUID) {
        if (!tx.inTransaction { repo.erase(organizationId, id, clock.instant()) }) throw NotFoundException("customer not found")
    }

    override suspend fun authenticate(organizationId: UUID, token: String?): CustomerRef? =
        if (token.isNullOrBlank()) null else require(organizationId, token).let { CustomerRef(it.id, it.email, it.name) }

    override suspend fun address(organizationId: UUID, customerId: UUID, addressId: UUID): SavedAddress? =
        repo.addresses(organizationId, customerId).firstOrNull { it.id == addressId }?.let { SavedAddress(it.recipient, it.line1, it.city, it.postalCode, it.country) }

    override suspend fun reminderContact(organizationId: UUID, customerId: UUID): CustomerRef? =
        repo.find(organizationId, customerId)?.takeIf { it.hasAccount && it.cartReminders }?.let { CustomerRef(it.id, it.email, it.name) }

    override suspend fun recordGuest(organizationId: UUID, email: String, name: String) =
        repo.insertGuestIfAbsent(organizationId, email.lowercase(), name.take(MAX_NAME), clock.instant())

    private suspend fun require(org: UUID, token: String?): Customer {
        val t = token?.takeIf { it.startsWith(TOKEN_PREFIX) && it.length <= 100 } ?: throw UnauthenticatedException("sign in required")
        return repo.findBySession(org, hash(t), clock.instant()) ?: throw UnauthenticatedException("session expired")
    }

    private suspend fun openSession(org: UUID, customer: Customer): CustomerSession {
        val raw = TOKEN_PREFIX + ByteArray(32).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val now = clock.instant()
        val expires = now.plus(SESSION)
        repo.openSession(org, customer.id, hash(raw), now, expires)
        return CustomerSession(customer, raw, expires)
    }

    private suspend fun change(c: Customer, name: String?, phone: String?): Customer {
        // Teléfono vacío = quitarlo; ausente = no cambiarlo.
        val next = c.copy(name = name?.let(::name) ?: c.name, phone = if (phone == null) c.phone else phone(phone))
        repo.update(next, clock.instant())
        return next
    }

    private suspend fun save(org: UUID, customerId: UUID, a: CustomerAddress): CustomerAddress {
        tx.inTransaction {
            if (a.isDefault) repo.clearDefault(org, customerId)
            if (!repo.saveAddress(org, customerId, a, clock.instant())) throw NotFoundException("address not found")
        }
        return a
    }

    private fun address(id: UUID, i: AddressInput, default: Boolean): CustomerAddress {
        fun text(v: String) = v.trim().also { if (it.isEmpty() || it.length > 200) throw InvalidInputException("invalid address") }
        val country = i.country.trim().uppercase()
        if (country.length != 2 || !country.all { it in 'A'..'Z' }) throw InvalidInputException("invalid country")
        return CustomerAddress(id, i.label.trim().take(60).ifEmpty { "Principal" }, text(i.recipient), text(i.line1), text(i.city), text(i.postalCode), country, default)
    }

    private fun email(v: String) = v.trim().lowercase().also { if (it.length > 254 || !EMAIL.matches(it)) throw InvalidInputException("invalid email") }
    private fun name(v: String) = v.trim().also { if (it.isEmpty() || it.length > MAX_NAME) throw InvalidInputException("invalid name") }
    private fun phone(v: String?) = v?.trim()?.ifEmpty { null }?.also { if (!PHONE.matches(it)) throw InvalidInputException("invalid phone") }
    private fun password(v: String) {
        if (v.length < 10 || v.toByteArray().size > MAX_PASSWORD_BYTES) throw InvalidInputException("password must have between 10 and $MAX_PASSWORD_BYTES characters")
    }

    private companion object {
        const val TOKEN_PREFIX = "scs_"
        const val MAX_ATTEMPTS = 5
        const val CODE_LENGTH = 8
        /** Sin 0/O ni 1/I: el comprador lo copia a mano. */
        const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val RESET_TTL: Duration = Duration.ofMinutes(30)
        val RESET_COOLDOWN: Duration = Duration.ofMinutes(1)
        const val MAX_ADDRESSES = 20
        const val MAX_NAME = 200
        const val MAX_PASSWORD_BYTES = 72   // límite de BCrypt: más allá truncaría en silencio
        val LOCK: Duration = Duration.ofMinutes(15)
        val SESSION: Duration = Duration.ofDays(30)
        val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
        val PHONE = Regex("^\\+?[0-9 ()-]{6,25}$")
        /** BCrypt válido de un valor aleatorio descartado: iguala el tiempo de respuesta cuando el correo no existe. */
        const val NO_ACCOUNT_HASH = "\$2a\$10\$nE3ovEYYh7duDAEjZdnmFe2Vuo.eR/S/yCrY/R16TaQPNCqmJU5U."
        fun hash(raw: String): String = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
