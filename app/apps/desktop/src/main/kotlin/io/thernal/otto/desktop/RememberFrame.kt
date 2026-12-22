package io.thernal.otto.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState
import io.thernal.otto.desktop.layout.DeskLayout
import io.thernal.otto.desktop.layout.WindowFrame

/**
 * Hands the window's size, position and maximised state to [layout] as they change. A maximised window keeps the
 * floating frame it came from, so un-maximising lands where it was.
 */
@Composable
internal fun RememberFrame(
    state: WindowState,
    layout: DeskLayout,
) {
    LaunchedEffect(state, layout) {
        snapshotFlow { Triple(state.position, state.size, state.placement) }.collect { (position, size, placement) ->
            val isMaximised = placement == WindowPlacement.Maximized
            val floating = layout.frame
            when {
                placement == WindowPlacement.Fullscreen -> Unit
                isMaximised && floating != null -> layout.saveFrame(floating.copy(isMaximised = true))
                position.isSpecified -> layout.saveFrame(
                    WindowFrame(
                        x = position.x.value.toInt(),
                        y = position.y.value.toInt(),
                        width = size.width.value.toInt(),
                        height = size.height.value.toInt(),
                        isMaximised = isMaximised,
                    ),
                )
            }
        }
    }
}
