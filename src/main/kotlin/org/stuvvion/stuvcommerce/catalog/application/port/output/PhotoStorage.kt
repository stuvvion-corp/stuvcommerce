package org.stuvvion.stuvcommerce.catalog.application.port.output

import java.nio.ByteBuffer
import org.reactivestreams.Publisher

class StoredPhoto(val contentType: String, val length: Long, val body: Publisher<ByteBuffer>)

/** Almacén de las fotos subidas por los comercios. El bucket es privado: las entrega este servicio. */
interface PhotoStorage {
    val configured: Boolean
    suspend fun put(key: String, bytes: ByteArray, contentType: String)
    /** Null si no existe. */
    suspend fun get(key: String): StoredPhoto?
}
