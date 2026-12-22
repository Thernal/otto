package io.thernal.otto.features.otto.api.domain.model

/** A photo chosen to go with a message: [bytes] a JPEG already scaled down so it fits the node it travels in. */
class OttoSharedPhoto(
    val name: String,
    val mime: String,
    val bytes: ByteArray,
)
