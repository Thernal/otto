package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable

/** A message found: [text] the part of it around the words. */
@Immutable
data class OttoSearchItem(
    val id: String,
    val kind: OttoMessageKind,
    val text: String,
    val time: String,
)
