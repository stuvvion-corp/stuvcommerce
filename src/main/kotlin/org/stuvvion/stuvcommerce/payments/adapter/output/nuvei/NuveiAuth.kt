package org.stuvvion.stuvcommerce.payments.adapter.output.nuvei

import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Autenticación de Paymentez en ambos sentidos. */
object NuveiAuth {
    /** `Auth-Token`: base64("APP-CODE;UNIX-SECONDS;sha256hex(app_key + unix_seconds)"). Caduca en segundos: se crea por petición. */
    fun token(appCode: String, appKey: String, epochSeconds: Long): String =
        Base64.getEncoder().encodeToString("$appCode;$epochSeconds;${digest("SHA-256", appKey + epochSeconds)}".toByteArray())

    /**
     * `stoken` del aviso. Paymentez tiene dos algoritmos: HMAC-SHA256 (64 caracteres), activo por defecto en las cuentas nuevas, y MD5 (32) en las antiguas.
     * Se acepta el que envíe la cuenta; la longitud los distingue.
     */
    fun stokenMatches(received: String, transactionId: String, appCode: String, userId: String, appKey: String): Boolean {
        val expected = when (received.length) {
            64 -> hmacStoken(transactionId, appCode, userId, appKey)
            32 -> legacyStoken(transactionId, appCode, userId, appKey)
            else -> return false
        }
        return MessageDigest.isEqual(expected.toByteArray(), received.lowercase().toByteArray())
    }

    fun hmacStoken(transactionId: String, appCode: String, userId: String, appKey: String): String =
        Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(appKey.toByteArray(), "HmacSHA256")) }.doFinal("${transactionId}_${appCode}_$userId".toByteArray()).hex()

    fun legacyStoken(transactionId: String, appCode: String, userId: String, appKey: String): String = digest("MD5", "${transactionId}_${appCode}_${userId}_$appKey")

    private fun digest(algorithm: String, value: String) = MessageDigest.getInstance(algorithm).digest(value.toByteArray()).hex()
    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
}
