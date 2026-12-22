package io.thernal.otto.features.sessions.impl.presentation.view.chat.model

import androidx.compose.runtime.Immutable

/** A photo or a file on the composer as its card shows it: [size] `1.5 KB`, empty for a photo. */
@Immutable
data class ChatAttachedItem(
    val id: String,
    val name: String,
    val isPhoto: Boolean,
    val size: String,
    val percent: Int?,
    val isFailed: Boolean,
)
