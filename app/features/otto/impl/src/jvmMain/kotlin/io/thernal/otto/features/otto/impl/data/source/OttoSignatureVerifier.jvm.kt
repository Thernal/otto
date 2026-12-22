package io.thernal.otto.features.otto.impl.data.source

import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.decodeHex
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

actual fun ottoSignatureVerifier(): OttoSignatureVerifier {
    return OttoSignatureVerifier(::isValid)
}

private fun isValid(
    key: String,
    text: String,
    signature: String,
): Boolean {
    val point = key.decodeBase64()?.takeIf { point -> point.size == POINT_BYTES } ?: return false
    val der = signature.decodeBase64() ?: return false
    return try {
        // JCA reads a public key as a SubjectPublicKeyInfo: P-256's header, then the point.
        val spec = X509EncodedKeySpec(SpkiHeader + point.toByteArray())
        val publicKey = KeyFactory.getInstance(EC).generatePublic(spec)
        Signature.getInstance(SHA256_WITH_ECDSA).run {
            initVerify(publicKey)
            update(text.encodeToByteArray())
            verify(der.toByteArray())
        }
    } catch (
        @Suppress("SwallowedException") unreadable: GeneralSecurityException,
    ) {
        false
    }
}

private const val POINT_BYTES = 65
private const val EC = "EC"
private const val SHA256_WITH_ECDSA = "SHA256withECDSA"
private val SpkiHeader = "3059301306072a8648ce3d020106082a8648ce3d030107034200".decodeHex().toByteArray()
