package io.thernal.otto.features.settings.impl.domain.model

/**
 * A desktop that asks to be added, read from its QR: [deviceId] it made for itself, its [publicKey] (P-256, SPKI,
 * base64) that will verify its commands, and the [name] it was given. The platform is always `desktop`.
 */
data class DesktopLink(
    val deviceId: String,
    val publicKey: String,
    val name: String,
)
