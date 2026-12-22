package io.thernal.otto.features.otto.impl.domain.model

/** Once the card ran, or why it did not: [error] is the Mac's reason. */
data class OttoActionResult(
    val exitCode: Int?,
    val output: String?,
    val error: String?,
    val at: Long,
)
