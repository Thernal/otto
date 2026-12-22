package io.thernal.otto.desktop.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import java.awt.BorderLayout
import javax.swing.JComponent
import javax.swing.JPanel

/**
 * A Swing view that menus and dialogs can lie over and still be clicked. On macOS Compose keeps Swing views above its
 * own layer, blending or not, and AWT gives a press to the deepest view that listens — the terminal, never the dialog
 * drawn over it. So while the window's [SwingCover] is covered the view is not there for the mouse: the press stays
 * with Compose's own panel around it, which hands it to the scene.
 */
@Composable
fun CoveredSwing(
    factory: () -> JComponent,
    modifier: Modifier = Modifier,
) {
    val cover = LocalSwingCover.current
    val holder = remember(cover) { SwingHolder(cover) }
    SwingPanel(
        factory = {
            holder.add(factory())
            holder
        },
        modifier = modifier,
        background = Color.Transparent,
    )
}

private class SwingHolder(private val cover: SwingCover) : JPanel(BorderLayout()) {
    init {
        isOpaque = false
    }

    override fun contains(
        x: Int,
        y: Int,
    ): Boolean {
        return !cover.isCovered && super.contains(x, y)
    }
}
