package io.thernal.otto.features.auth.api.domain.model

/**
 * A Mac's public keys as this phone pinned them when it paired at that Mac: [seal] and [sign] are SEC1 uncompressed
 * P-256 points in base64url, [kid] their id — the one the Mac's QR showed.
 */
data class MacPin(
    val kid: String,
    val seal: String,
    val sign: String,
)
