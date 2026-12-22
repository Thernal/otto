package io.thernal.otto.features.otto.api.presentation.pane

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/**
 * Draws one of Otto's screens inside another feature's layout — a tab — with its own state and navigation: what it
 * opens goes on the navigator the pane is given as `LocalNavigator`.
 */
interface OttoPaneRenderer {
    @Composable
    fun Render(
        params: OttoPaneParams,
        modifier: Modifier,
    )
}

val LocalOttoPaneRenderer = compositionLocalOf<OttoPaneRenderer> { PreviewOttoPaneRenderer }

/** Draws nothing, so a preview of the layout around a pane composes without the feature installed. */
private object PreviewOttoPaneRenderer : OttoPaneRenderer {
    @Composable
    override fun Render(
        params: OttoPaneParams,
        modifier: Modifier,
    ) {
        // Intentionally empty: a preview renders the layout, not the pane inside it.
    }
}

@Composable
fun OttoPane(
    params: OttoPaneParams,
    modifier: Modifier = Modifier,
) {
    LocalOttoPaneRenderer.current.Render(params = params, modifier = modifier)
}
