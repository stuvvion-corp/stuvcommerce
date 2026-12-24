package org.stuvvion.stuvcommerce.catalog.application.service

import java.util.UUID
import org.stuvvion.stuvcommerce.catalog.application.port.output.PhotoStorage
import org.stuvvion.stuvcommerce.catalog.application.port.output.StoredPhoto
import org.stuvvion.stuvcommerce.catalog.domain.model.PhotoFormat
import org.stuvvion.stuvcommerce.entitlements.api.EntitlementsGate
import org.stuvvion.stuvcommerce.shared.domain.EntitlementException
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException
import org.stuvvion.stuvcommerce.shared.domain.NotFoundException
import org.stuvvion.stuvcommerce.shared.domain.UnavailableException

/**
 * Fotos de productos y categorías. Se guardan en `commerce/{organización}/{uuid}.{ext}` y la ficha del producto guarda la dirección
 * pública permanente `{publicUrl}/media/{organización}/{archivo}`, que este servicio entrega desde el bucket privado.
 */
class PhotoService(private val storage: PhotoStorage, private val gate: EntitlementsGate, private val publicUrl: String) {
    private val base = publicUrl.trim().trimEnd('/')
    private val available get() = storage.configured && base.startsWith("https://")

    suspend fun upload(organizationId: UUID, bytes: ByteArray): String {
        if (!available) throw UnavailableException("photo uploads are not configured on this server")
        if (!gate.forOrganization(organizationId).active) throw EntitlementException("an active subscription is required to upload photos")
        if (bytes.size > MAX_BYTES) throw InvalidInputException("photo larger than ${MAX_BYTES / 1024 / 1024} MB")
        // El tipo sale de los primeros bytes, no de lo que declare quien sube: así nunca se sirve HTML o SVG como imagen.
        val format = PhotoFormat.detect(bytes) ?: throw InvalidInputException("only JPEG, PNG or WebP photos are accepted")
        val file = "${UUID.randomUUID()}.${format.extension}"
        storage.put(key(organizationId, file), bytes, format.mimeType)
        return "$base/media/$organizationId/$file"
    }

    /** Pública: las fotos de una tienda lo son y el nombre es aleatorio. */
    suspend fun download(organizationId: UUID, file: String): StoredPhoto =
        file.takeIf { storage.configured && FILE.matches(it) }?.let { storage.get(key(organizationId, it)) } ?: throw NotFoundException("photo not found")

    private fun key(organizationId: UUID, file: String) = "commerce/$organizationId/$file"

    companion object {
        const val MAX_BYTES = 5 * 1024 * 1024
        private val FILE = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|png|webp)")
    }
}
