package org.stuvvion.stuvcommerce.storefront.application.service

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.util.Base64
import java.util.UUID
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.storefront.api.StoreKeyDirectory
import org.stuvvion.stuvcommerce.storefront.application.port.input.CreatedStoreKey
import org.stuvvion.stuvcommerce.storefront.application.port.input.ManageStoreKeys
import org.stuvvion.stuvcommerce.storefront.application.port.output.StoreKeyRepository
import org.stuvvion.stuvcommerce.storefront.domain.model.StoreKey

class StoreKeyService(private val repo: StoreKeyRepository, private val clock: Clock, private val random: SecureRandom = SecureRandom()) : ManageStoreKeys, StoreKeyDirectory {

    override suspend fun create(organizationId: UUID, label: String): CreatedStoreKey {
        val clean = label.trim()
        if (clean.isEmpty() || clean.length > 80) throw InvalidInputException("label must be 1-80 characters")
        val raw = "sck_" + ByteArray(32).also(random::nextBytes).let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }
        val key = StoreKey(UUID.randomUUID(), organizationId, clean, hash(raw), clock.instant(), null)
        repo.insert(key)
        return CreatedStoreKey(key, raw)
    }

    override suspend fun list(organizationId: UUID): List<StoreKey> = repo.list(organizationId)

    override suspend fun revoke(organizationId: UUID, id: UUID) {
        if (!repo.revoke(organizationId, id, clock.instant())) throw NotFoundException("store key not found")
    }

    override suspend fun resolve(rawKey: String): UUID? =
        if (!rawKey.startsWith("sck_") || rawKey.length > 100) null else repo.findActiveByHash(hash(rawKey))?.organizationId

    companion object {
        fun hash(raw: String): String = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
