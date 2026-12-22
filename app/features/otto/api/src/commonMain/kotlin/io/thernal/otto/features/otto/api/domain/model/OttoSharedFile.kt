package io.thernal.otto.features.otto.api.domain.model

/**
 * A file chosen to go with a message: its bytes stay where they are, at [uri]; [size] is `null` when the system gave
 * none.
 */
class OttoSharedFile(
    val uri: String,
    val name: String,
    val mime: String,
    val size: Long?,
)
