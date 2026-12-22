package io.thernal.otto.features.auth.impl.data.mapper

import io.thernal.otto.core.protocol.MacKeysDto
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.auth.impl.data.model.MacPinDto
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

/**
 * The pin of these keys for [macId], or `null` unless their `kid` — the first 16 bytes of SHA-256 over `seal`'s and
 * `sign`'s 65 bytes, then the `macId` — is [qrKid], the one the Mac's own screen showed. The node's own `kid` is not
 * trusted: Firebase alone could have written it.
 */
internal fun MacKeysDto.toMacPinDto(
    macId: String,
    qrKid: String,
): MacPinDto? {
    val sealPoint = seal.decodePoint() ?: return null
    val signPoint = sign.decodePoint() ?: return null
    val hashed = sealPoint + signPoint + macId.encodeToByteArray()
    val computed = hashed.toByteString().sha256().substring(endIndex = KID_BYTES).base64Url().trimEnd(PADDING)
    return MacPinDto(kid = computed, seal = seal, sign = sign).takeIf { computed == qrKid }
}

internal fun MacPinDto.toMacPin(): MacPin {
    return MacPin(kid = kid, seal = seal, sign = sign)
}

/** A SEC1 uncompressed P-256 point: `04`, then 32 bytes of x and 32 of y. */
private fun String.decodePoint(): ByteArray? {
    val bytes = decodeBase64()?.toByteArray() ?: return null
    return bytes.takeIf { point -> point.size == POINT_BYTES && point.first() == UNCOMPRESSED }
}

private const val KID_BYTES = 16
private const val POINT_BYTES = 65
private const val UNCOMPRESSED: Byte = 0x04
private const val PADDING = '='
