package io.thernal.otto.features.otto.impl.presentation.view.otto.file.model

import androidx.compose.runtime.Immutable

/**
 * Where a file is: [OnMac] still to be taken, [Downloading] to [Downloading.progress] of one, [Saved] on this phone,
 * [Gone] from the database — still on the Mac — or [Failed] to be read, to be tried again.
 */
@Immutable
sealed interface OttoFilePhase {
    data object OnMac : OttoFilePhase

    data class Downloading(
        val progress: Float,
    ) : OttoFilePhase

    data object Saved : OttoFilePhase

    data object Gone : OttoFilePhase

    data object Failed : OttoFilePhase
}
