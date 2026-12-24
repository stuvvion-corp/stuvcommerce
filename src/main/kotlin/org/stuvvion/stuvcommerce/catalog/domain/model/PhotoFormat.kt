package org.stuvvion.stuvcommerce.catalog.domain.model

enum class PhotoFormat(val extension: String, val mimeType: String) {
    JPEG("jpg", "image/jpeg"), PNG("png", "image/png"), WEBP("webp", "image/webp");

    companion object {
        fun detect(b: ByteArray): PhotoFormat? {
            fun at(offset: Int, vararg signature: Int) = b.size >= offset + signature.size && signature.indices.all { b[offset + it] == signature[it].toByte() }
            return when {
                at(0, 0xFF, 0xD8, 0xFF) -> JPEG
                at(0, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> PNG
                at(0, 0x52, 0x49, 0x46, 0x46) && at(8, 0x57, 0x45, 0x42, 0x50) -> WEBP
                else -> null
            }
        }
    }
}
