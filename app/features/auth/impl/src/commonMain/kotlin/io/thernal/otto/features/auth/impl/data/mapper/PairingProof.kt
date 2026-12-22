package io.thernal.otto.features.auth.impl.data.mapper

import okio.ByteString.Companion.encodeUtf8

/**
 * Where the pairing of the [code] on the computer's screen is in the database: named by the first 16 bytes of its
 * SHA-256, so whoever reads the database does not learn the code.
 */
internal fun pairingNode(code: String): String {
    return code.encodeUtf8().sha256().substring(endIndex = NODE_BYTES).base64Url().trimEnd(PADDING)
}

/** Shows the computer that this phone read its [code], and that [publicKey] is this phone's: an HMAC-SHA256 by it. */
internal fun pairingProof(
    code: String,
    userId: String,
    deviceId: String,
    publicKey: String,
): String {
    return "$userId\n$deviceId\n$publicKey".encodeUtf8()
        .hmacSha256(key = code.encodeUtf8())
        .base64Url()
        .trimEnd(PADDING)
}

private const val NODE_BYTES = 16
private const val PADDING = '='
