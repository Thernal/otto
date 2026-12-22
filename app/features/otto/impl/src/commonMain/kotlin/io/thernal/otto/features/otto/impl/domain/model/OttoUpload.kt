package io.thernal.otto.features.otto.impl.domain.model

/** A file the picker chose: its bytes stay where they are, at [uri]; [size] is `null` when the system gave none. */
class OttoPickedFile(
    val uri: String,
    val name: String,
    val mime: String,
    val size: Long?,
)

/** A file the phone sends with a message, [id] its upload key: it goes to Storage from [uri], never through memory. */
data class OttoUpload(
    val id: String,
    val uri: String,
    val name: String,
    val mime: String,
    val size: Long,
)
