package org.stuvvion.stuvcommerce.storefront.application.service

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.util.Base64
import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.storefront.api.ResolvedStoreKey
import org.stuvvion.stuvcommerce.storefront.api.StoreKeyDirectory
import org.stuvvion.stuvcommerce.storefront.application.port.input.CreatedStoreKey
import org.stuvvion.stuvcommerce.storefront.application.port.input.ManageStoreKeys
import org.stuvvion.stuvcommerce.storefront.application.port.output.StoreKeyRepository
import org.stuvvion.stuvcommerce.storefront.domain.model.StoreKey
import org.stuvvion.stuvcommerce.stores.api.StoreDirectory

class StoreKeyService(
    private val repo: StoreKeyRepository,
    private val stores: StoreDirectory,
    private val clock: Clock,
    private val random: SecureRandom = SecureRandom(),
) : ManageStoreKeys, StoreKeyDirectory {

    override suspend fun create(organizationId: UUID, label: String, storeId: UUID?): CreatedStoreKey {
        val clean = label.trim()
        if (clean.isEmpty() || clean.length > 80) throw InvalidInputException("label must be 1-80 characters")
        // La tienda se valida contra la organización del token: nunca se vincula una clave a una tienda ajena.
        if (storeId != null && stores.find(organizationId, storeId) == null) throw NotFoundException("store not found")
        val raw = "sck_" + ByteArray(32).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val key = StoreKey(UUID.randomUUID(), organizationId, clean, hash(raw), clock.instant(), null, storeId)
        repo.insert(key)
        return CreatedStoreKey(key, raw)
    }

    override suspend fun list(organizationId: UUID): List<StoreKey> = repo.list(organizationId)

    override suspend fun revoke(organizationId: UUID, id: UUID) {
        if (!repo.revoke(organizationId, id, clock.instant())) throw NotFoundException("store key not found")
    }

    override suspend fun resolve(rawKey: String): ResolvedStoreKey? {
        if (!rawKey.startsWith("sck_") || rawKey.length > 100) return null
        val key = repo.findActiveByHash(hash(rawKey)) ?: return null
        val storeId = key.storeId ?: return ResolvedStoreKey(key.organizationId, null)
        // Desactivar una tienda corta de inmediato el acceso de sus claves, sin tener que revocarlas una a una.
        return if (stores.find(key.organizationId, storeId)?.active == true) ResolvedStoreKey(key.organizationId, storeId) else null
    }

    companion object {
        fun hash(raw: String): String = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
