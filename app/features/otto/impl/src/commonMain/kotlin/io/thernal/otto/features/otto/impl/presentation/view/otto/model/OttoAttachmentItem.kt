package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable

/** A file chip of the composer: [name] and [size] as people read it, no preview; [percent] while it uploads. */
@Immutable
data class OttoAttachmentItem(
    val id: String,
    val name: String,
    val size: String,
    val percent: Int?,
    val isFailed: Boolean,
)
