package org.stuvvion.stuvcommerce.catalog

import java.nio.ByteBuffer
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.reactivestreams.Publisher
import reactor.core.publisher.Mono
import org.stuvvion.stuvcommerce.catalog.application.port.output.PhotoStorage
import org.stuvvion.stuvcommerce.catalog.application.port.output.StoredPhoto
import org.stuvvion.stuvcommerce.catalog.application.service.PhotoService
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.entitlements.api.OrgEntitlements
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shared.domain.UnavailableException

class PhotoServiceTest {
    private class Storage(override val configured: Boolean = true) : PhotoStorage {
        val saved = mutableMapOf<String, String>()
        override suspend fun put(key: String, bytes: ByteArray, contentType: String) { saved[key] = contentType }
        override suspend fun get(key: String) = saved[key]?.let { StoredPhoto(it, 5, Mono.just(ByteBuffer.wrap(ByteArray(5))) as Publisher<ByteBuffer>) }
    }
    private fun gate(active: Boolean) = object : EntitlementsGate {
        override suspend fun forOrganization(organizationId: UUID) = OrgEntitlements(active, null, null)
    }
    private val org = UUID.randomUUID()
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0, 1)

    @Test fun `stores the photo under the organization and returns a permanent url`() = runTest {
        val storage = Storage()
        val service = PhotoService(storage, gate(true), "https://shop.example/")
        val url = service.upload(org, jpeg)
        assertTrue(url.startsWith("https://shop.example/media/$org/") && url.endsWith(".jpg"))
        val file = url.substringAfterLast('/')
        assertEquals("image/jpeg", storage.saved["commerce/$org/$file"])
        assertEquals("image/jpeg", service.download(org, file).contentType)
        assertFailsWith<NotFoundException> { service.download(UUID.randomUUID(), file) }
    }

    @Test fun `rejects what is not a photo, what is too large and accounts without a plan`() = runTest {
        val storage = Storage()
        val service = PhotoService(storage, gate(true), "https://shop.example")
        assertFailsWith<InvalidInputException> { service.upload(org, "<svg onload=alert(1)>".encodeToByteArray()) }
        assertFailsWith<InvalidInputException> { service.upload(org, jpeg.copyOf(PhotoService.MAX_BYTES + 1)) }
        assertFailsWith<EntitlementException> { PhotoService(storage, gate(false), "https://shop.example").upload(org, jpeg) }
        assertTrue(storage.saved.isEmpty())
        assertFailsWith<NotFoundException> { service.download(org, "../../projects/secret.jpg") }
    }

    @Test fun `is off without a bucket or an https public url`() = runTest {
        assertFailsWith<UnavailableException> { PhotoService(Storage(false), gate(true), "https://shop.example").upload(org, jpeg) }
        assertFailsWith<UnavailableException> { PhotoService(Storage(), gate(true), "").upload(org, jpeg) }
    }
}
