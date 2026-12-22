package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import androidx.compose.runtime.Immutable

/**
 * A photo or a file put on the agent's next message: uploaded to its computer as soon as it is chosen. [percent] says
 * how far while it goes, [uploadId] names it once the server holds it, [isFailed] when it did not go.
 */
@Immutable
data class ChatAttachment(
    val id: String,
    val name: String,
    val isPhoto: Boolean,
    val size: Long?,
    val percent: Int? = 0,
    val uploadId: String? = null,
    val isFailed: Boolean = false,
)
