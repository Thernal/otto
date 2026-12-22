package io.thernal.otto.desktop.home

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.DropdownParams
import io.thernal.otto.core.designsystem.overlay.api.presentation.dropdown.DropdownRenderer

/**
 * Whether something is drawn over the window's Swing views. While it is, the mouse is Compose's everywhere in the
 * window: [CoveredSwing] reads this and lets every press through to what lies over it.
 */
@Stable
class SwingCover {
    private var count by mutableIntStateOf(0)

    val isCovered: Boolean
        get() = count > 0

    internal fun add() {
        count++
    }

    internal fun remove() {
        count--
    }
}

/** The window's [SwingCover]; one that is never covered outside [DeskOverlays]. */
val LocalSwingCover = staticCompositionLocalOf { SwingCover() }

/** Says the window's Swing views are covered, for as long as it is composed. */
@Composable
fun CoverSwing() {
    val cover = LocalSwingCover.current
    DisposableEffect(cover) {
        cover.add()
        onDispose { cover.remove() }
    }
}

/** A menu covers the Swing views too: overlay-kit counts only its modal overlays as blocking, and a menu is not one. */
internal class CoveringDropdownRenderer(private val renderer: DropdownRenderer) : DropdownRenderer {
    @Composable
    override fun Render(
        params: DropdownParams,
        menuContent: @Composable ColumnScope.() -> Unit,
        modifier: Modifier,
        content: @Composable BoxScope.() -> Unit,
    ) {
        if (params.isExpanded && params.isEnabled) {
            CoverSwing()
        }
        renderer.Render(
            params = params,
            menuContent = menuContent,
            modifier = modifier,
            content = content,
        )
    }
}
