package io.thernal.otto.features.otto.impl.domain.model

/** A photo put on a message: [bytes] a JPEG already scaled down so it fits the database node it travels in. */
class OttoPhoto(
    val name: String,
    val mime: String,
    val bytes: ByteArray,
)
