package org.stuvvion.stuvcommerce.payments.application.service

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.util.UUID
import org.stuvvion.stuvcommerce.payments.application.port.input.ManageNuveiAccount
import org.stuvvion.stuvcommerce.payments.application.port.input.NuveiAccountInput
import org.stuvvion.stuvcommerce.payments.application.port.input.QueryPaymentConfig
import org.stuvvion.stuvcommerce.payments.application.port.input.StorefrontPaymentConfig
import org.stuvvion.stuvcommerce.payments.application.port.output.NuveiAccountRepository
import org.stuvvion.stuvcommerce.payments.application.port.output.SecretCipher
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiAccount
import org.stuvvion.stuvcommerce.payments.domain.model.NuveiEnvironment
import org.stuvvion.stuvcommerce.shared.domain.ConflictException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException

/** [cipher] es null cuando el despliegue usa la pasarela simulada: entonces no se aceptan credenciales reales. */
class NuveiAccountService(private val repo: NuveiAccountRepository, private val cipher: SecretCipher?, private val clock: Clock,
    /** Solo si se cobra a través de STUVVION PAYMENTS: ¿la organización tiene una pasarela encendida? */
    private val redirectReady: (suspend (UUID) -> Boolean)? = null,
) : ManageNuveiAccount, QueryPaymentConfig {

    override suspend fun account(organizationId: UUID): NuveiAccount? = if (cipher == null) null else repo.find(organizationId)

    override suspend fun save(organizationId: UUID, input: NuveiAccountInput): NuveiAccount {
        if (cipher == null) throw ConflictException("nuvei is not enabled in this deployment")
        val current = repo.find(organizationId)
        val key = input.appKey?.trim()?.ifEmpty { null }
        // Cambiar de cuenta o de entorno con la clave anterior dejaría la tienda sin poder cobrar.
        val sameAccount = current != null && current.appCode == input.appCode.trim() && current.environment == input.environment
        if (key == null && !sameAccount) throw InvalidInputException("appKey is required")
        if (input.vatPercent < BigDecimal.ZERO || input.vatPercent >= BigDecimal(100)) throw InvalidInputException("invalid vatPercent")
        val account = NuveiAccount(
            organizationId, input.environment, code(input.appCode), key?.let { cipher.encrypt(code(it), context(organizationId)) } ?: current!!.appKeyCipher,
            code(input.clientAppCode), code(input.clientAppKey), input.vatPercent.setScale(2, RoundingMode.HALF_UP), input.enabled, clock.instant(),
        )
        repo.save(account)
        return account
    }

    override suspend fun storefront(organizationId: UUID): StorefrontPaymentConfig? {
        redirectReady?.let { return if (it(organizationId)) StorefrontPaymentConfig("stuvpayments", null, null, null) else null }
        if (cipher == null) return StorefrontPaymentConfig("sandbox", null, null, null)
        val a = repo.find(organizationId)?.takeIf { it.enabled } ?: return null
        return StorefrontPaymentConfig("nuvei", if (a.environment == NuveiEnvironment.LIVE) "prod" else "stg", a.clientAppCode, a.clientAppKey)
    }

    private fun code(v: String) = v.trim().also { if (it.isEmpty() || it.length > 200 || it.any { c -> c.isWhitespace() || c.isISOControl() }) throw InvalidInputException("invalid credential format") }

    companion object { fun context(organizationId: UUID) = "nuvei:$organizationId" }
}
