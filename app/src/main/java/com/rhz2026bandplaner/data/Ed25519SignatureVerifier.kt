package com.rhz2026bandplaner.data

import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.util.Base64

/**
 * Standardkonforme RFC-8032-Ed25519-Signaturprüfung über BouncyCastle (`bcprov-jdk18on`).
 *
 * - Vollständig kompatibel ab Android API 26 (`minSdk = 26`) sowie JVM 11 Unit-Tests.
 * - Keine selbst entwickelte Kryptografie.
 * - Ausschließlich Verifikation (keine privaten Schlüssel im Produktivcode).
 */
object Ed25519SignatureVerifier {

    const val PUBLIC_KEY_LENGTH_BYTES: Int = 32
    const val SIGNATURE_LENGTH_BYTES: Int = 64

    fun decodeBase64Strict(base64Text: String): ByteArray? {
        val cleaned = base64Text.trim()
        if (cleaned.isEmpty()) return null
        return try {
            Base64.getDecoder().decode(cleaned)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    /**
     * Prüft eine 64-Byte-Ed25519-Signatur gegen einen 32-Byte-Raw-Public-Key.
     */
    fun verify(
        message: ByteArray,
        signatureBytes: ByteArray,
        rawPublicKeyBytes: ByteArray,
    ): Boolean {
        if (signatureBytes.size != SIGNATURE_LENGTH_BYTES) return false
        if (rawPublicKeyBytes.size != PUBLIC_KEY_LENGTH_BYTES) return false

        return try {
            val publicKeyParams = Ed25519PublicKeyParameters(rawPublicKeyBytes, 0)
            val signer = Ed25519Signer()
            signer.init(false, publicKeyParams)
            signer.update(message, 0, message.size)
            signer.verifySignature(signatureBytes)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Komfort-Überladung mit Base64-kodierter Signatur und Base64-kodiertem 32-Byte-Public-Key.
     */
    fun verifyBase64(
        message: ByteArray,
        signatureBase64: String,
        publicKeyBase64: String,
    ): Boolean {
        val sigBytes = decodeBase64Strict(signatureBase64) ?: return false
        val pubBytes = decodeBase64Strict(publicKeyBase64) ?: return false
        return verify(message, sigBytes, pubBytes)
    }
}
