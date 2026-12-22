package io.thernal.otto.features.otto.impl.data.source

/**
 * Checks a Mac's signature on a card: ECDSA P-256 with SHA-256 over [text] as UTF-8; [key] is the Mac's `sign` key, a
 * SEC1 uncompressed point in base64url, and [signature] DER in base64. A key or signature it cannot read fails.
 */
fun interface OttoSignatureVerifier {
    fun isValid(
        key: String,
        text: String,
        signature: String,
    ): Boolean
}

expect fun ottoSignatureVerifier(): OttoSignatureVerifier
