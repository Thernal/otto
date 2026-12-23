package io.thernal.otto.features.otto.api.domain.model

/** A file an agent handed the owner, in the message [messageId]; [title] is what it said of it. */
data class OttoHandedFile(
    val messageId: String,
    val fileId: String,
    val name: String,
    val mime: String,
    val size: Long,
    val title: String?,
    /** The computer's copy, `~` for the home folder. */
    val path: String?,
    val createdAt: Long,
)
