package io.thernal.otto.features.otto.api.presentation.pane

import androidx.compose.runtime.Immutable

/**
 * Which of Otto's screens a pane shows: the manager chat — the app's first screen.
 */
@Immutable
sealed interface OttoPaneParams {
    data object Chat : OttoPaneParams
}
