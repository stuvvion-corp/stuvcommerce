package org.stuvvion.stuvcommerce.catalog.adapter.output.s3

import java.util.concurrent.CompletionException
import kotlinx.coroutines.future.await
import org.stuvvion.stuvcommerce.catalog.application.port.output.PhotoStorage
import org.stuvvion.stuvcommerce.catalog.application.port.output.StoredPhoto
import software.amazon.awssdk.core.async.AsyncRequestBody
import software.amazon.awssdk.core.async.AsyncResponseTransformer
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3AsyncClient
import software.amazon.awssdk.services.s3.model.GetObjectRequest
import software.amazon.awssdk.services.s3.model.NoSuchKeyException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.ServerSideEncryption

/** Bucket privado; credenciales = rol IAM de la instancia. Sin bucket, las fotos subidas quedan apagadas. */
class S3PhotoStorage(private val bucket: String, region: String) : PhotoStorage, AutoCloseable {
    private val client: S3AsyncClient? = if (bucket.isBlank()) null else S3AsyncClient.builder().region(Region.of(region)).build()
    override val configured: Boolean get() = client != null

    override suspend fun put(key: String, bytes: ByteArray, contentType: String) {
        val request = PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).contentLength(bytes.size.toLong())
            .serverSideEncryption(ServerSideEncryption.AES256).build()
        client!!.putObject(request, AsyncRequestBody.fromBytes(bytes)).await()
    }

    override suspend fun get(key: String): StoredPhoto? = try {
        val body = client!!.getObject(GetObjectRequest.builder().bucket(bucket).key(key).build(), AsyncResponseTransformer.toPublisher()).await()
        StoredPhoto(body.response().contentType(), body.response().contentLength(), body)
    } catch (e: Exception) {
        val cause = (e as? CompletionException)?.cause ?: e
        if (cause is NoSuchKeyException) null else throw cause
    }

    override fun close() { client?.close() }
}
