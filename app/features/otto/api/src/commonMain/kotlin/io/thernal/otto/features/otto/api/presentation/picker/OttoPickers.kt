package io.thernal.otto.features.otto.api.presentation.picker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import io.thernal.otto.features.otto.api.domain.model.OttoSharedFile
import io.thernal.otto.features.otto.api.domain.model.OttoSharedPhoto

/**
 * Otto's photo and file pickers, for another feature's composer (an agent's chat): each opens the system's picker and
 * hands what was chosen on; `null` where the platform has none, and the composer then offers no clip.
 */
interface OttoPickers {
    @Composable
    fun rememberPhotoPicker(onPicked: (OttoSharedPhoto) -> Unit): (() -> Unit)?

    @Composable
    fun rememberFilePicker(onPicked: (OttoSharedFile) -> Unit): (() -> Unit)?
}

val LocalOttoPickers = compositionLocalOf<OttoPickers> { NoOttoPickers }

/** No pickers, so a preview of a composer composes without the feature installed. */
private object NoOttoPickers : OttoPickers {
    @Composable
    override fun rememberPhotoPicker(onPicked: (OttoSharedPhoto) -> Unit): (() -> Unit)? = null

    @Composable
    override fun rememberFilePicker(onPicked: (OttoSharedFile) -> Unit): (() -> Unit)? = null
}
