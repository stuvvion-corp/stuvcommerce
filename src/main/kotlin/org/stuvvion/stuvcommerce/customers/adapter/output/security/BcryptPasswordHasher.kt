package org.stuvvion.stuvcommerce.customers.adapter.output.security

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.stuvvion.stuvcommerce.customers.application.port.output.PasswordHasher

/** BCrypt fuera del event loop: cada cálculo cuesta decenas de milisegundos de CPU. */
class BcryptPasswordHasher : PasswordHasher {
    private val encoder = BCryptPasswordEncoder()
    override suspend fun hash(password: String): String = withContext(Dispatchers.Default) { encoder.encode(password)!! }
    override suspend fun matches(password: String, hash: String): Boolean = withContext(Dispatchers.Default) { encoder.matches(password, hash) }
}
