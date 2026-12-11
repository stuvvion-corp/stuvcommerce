package org.stuvvion.stuvcommerce.storefront

import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.stuvvion.stuvcommerce.storefront.application.port.output.StoreKeyRepository
import org.stuvvion.stuvcommerce.storefront.application.service.StoreKeyService
import org.stuvvion.stuvcommerce.storefront.domain.model.StoreKey
import org.stuvvion.stuvcommerce.support.MutableClock
import org.stuvvion.stuvcommerce.support.ORG

class StoreKeyServiceTest {
    private class Repo : StoreKeyRepository {
        val keys = mutableListOf<StoreKey>()
        override suspend fun insert(k: StoreKey) { keys += k }
        override suspend fun findActiveByHash(hash: String) = keys.firstOrNull { it.keyHash == hash && it.revokedAt == null }
        override suspend fun list(org: UUID) = keys.filter { it.organizationId == org }
        override suspend fun revoke(org: UUID, id: UUID, at: Instant): Boolean {
            val i = keys.indexOfFirst { it.id == id && it.organizationId == org && it.revokedAt == null }
            if (i < 0) return false
            keys[i] = keys[i].copy(revokedAt = at); return true
        }
    }
    private val repo = Repo()
    private val service = StoreKeyService(repo, MutableClock())

    @Test fun `the raw key resolves to its organization and only its hash is stored`() = runTest {
        val c = service.create(ORG, "Web")
        assertTrue(c.rawKey.startsWith("sck_"))
        assertEquals(ORG, service.resolve(c.rawKey))
        assertFalse(repo.keys.any { it.keyHash == c.rawKey })
        assertEquals(64, repo.keys.single().keyHash.length)
    }

    @Test fun `revoked or unknown keys do not resolve`() = runTest {
        val c = service.create(ORG, "Web")
        service.revoke(ORG, c.key.id)
        assertNull(service.resolve(c.rawKey))
        assertNull(service.resolve("sck_nope"))
        assertNull(service.resolve("not-a-key"))
    }

    @Test fun `another organization cannot revoke the key`() = runTest {
        val c = service.create(ORG, "Web")
        val other = UUID.randomUUID()
        kotlin.test.assertFailsWith<org.stuvvion.stuvcommerce.shared.domain.NotFoundException> { service.revoke(other, c.key.id) }
        assertNotNull(service.resolve(c.rawKey))
    }
}
