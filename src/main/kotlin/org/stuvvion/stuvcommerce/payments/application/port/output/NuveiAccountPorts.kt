package org.stuvvion.stuvcommerce.payments.application.port.output

import java.util.UUID
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiAccount

interface NuveiAccountRepository {
    suspend fun find(org: UUID): NuveiAccount?
    suspend fun save(account: NuveiAccount)
}

/** Cifrado autenticado. `context` ata el valor a su dueño: copiado a otra organización no se puede descifrar. */
interface SecretCipher {
    fun encrypt(plain: String, context: String): String
    fun decrypt(cipher: String, context: String): String
}
