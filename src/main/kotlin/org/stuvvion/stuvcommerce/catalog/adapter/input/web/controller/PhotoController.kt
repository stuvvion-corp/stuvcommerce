package org.stuvvion.stuvcommerce.catalog.adapter.input.web.controller

import java.nio.ByteBuffer
import java.time.Duration
import java.util.UUID
import kotlinx.coroutines.reactor.awaitSingleOrNull
import org.springframework.core.io.buffer.DataBufferLimitException
import org.springframework.core.io.buffer.DataBufferUtils
import org.springframework.http.CacheControl
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ServerWebExchange
import reactor.core.publisher.Flux
import org.stuvvion.stuvcommerce.catalog.application.service.PhotoService
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.organizationId
import org.stuvvion.stuvcommerce.shared.adapter.input.web.security.requireOwner
import org.stuvvion.stuvcommerce.shared.domain.InvalidInputException

data class UploadedPhotoResponse(val url: String)

@RestController
class PhotoController(private val photos: PhotoService) {

    /** El cuerpo son los bytes de la foto (JPEG, PNG o WebP, hasta 5 MB). Devuelve la dirección https para la ficha. */
    @PostMapping("/api/v1/admin/photos", consumes = ["image/jpeg", "image/png", "image/webp", "application/octet-stream"])
    @ResponseStatus(HttpStatus.CREATED)
    suspend fun upload(auth: Authentication, exchange: ServerWebExchange): UploadedPhotoResponse {
        auth.requireOwner()
        val buffer = try {
            DataBufferUtils.join(exchange.request.body, PhotoService.MAX_BYTES).awaitSingleOrNull()
        } catch (e: DataBufferLimitException) {
            throw InvalidInputException("photo larger than ${PhotoService.MAX_BYTES / 1024 / 1024} MB")
        } ?: throw InvalidInputException("empty body")
        val bytes = ByteArray(buffer.readableByteCount()).also { buffer.read(it) }
        DataBufferUtils.release(buffer)
        return UploadedPhotoResponse(photos.upload(auth.organizationId(), bytes))
    }

    /** El nombre es único y el contenido no cambia: el navegador puede guardarlo para siempre. */
    @GetMapping("/media/{organizationId}/{file}")
    suspend fun download(@PathVariable organizationId: UUID, @PathVariable file: String): ResponseEntity<Flux<ByteBuffer>> {
        val photo = photos.download(organizationId, file)
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(photo.contentType)).contentLength(photo.length)
            .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
            .header("X-Content-Type-Options", "nosniff")
            .header("Access-Control-Allow-Origin", "*") // la web del comerciante la carga desde otro origen
            .body(Flux.from(photo.body))
    }
}
