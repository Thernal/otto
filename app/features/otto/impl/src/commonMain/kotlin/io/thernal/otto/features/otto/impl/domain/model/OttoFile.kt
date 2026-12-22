package io.thernal.otto.features.otto.impl.domain.model

/** A file a message hands the owner; [path] is the Mac's copy, `~` for the home folder. */
data class OttoFile(
    val fileId: String,
    val name: String,
    val mime: String,
    val size: Long,
    val title: String?,
    val path: String?,
)
