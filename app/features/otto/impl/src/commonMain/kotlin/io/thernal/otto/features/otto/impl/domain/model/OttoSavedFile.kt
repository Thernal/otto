package io.thernal.otto.features.otto.impl.domain.model

/** A file saved on this phone: where it is, and its start as text; [isCut] when it was longer than what is read. */
data class OttoSavedFile(
    val path: String,
    val text: String,
    val isCut: Boolean,
)
