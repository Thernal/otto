package io.thernal.otto.desktop.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import java.awt.BorderLayout
import java.awt.Rectangle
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
    openings: SwingOpenings? = null,
) {
    val cover = LocalSwingCover.current
    val holder = remember(cover, openings) { SwingHolder(cover, openings) }
    SwingPanel(
        factory = {
            holder.add(factory())
            holder
        },
        modifier = modifier,
        background = Color.Transparent,
    )
}

/** Where something small lies over a Swing view that is otherwise used as ever, in the view's own points: the mouse is Compose's there. */
class SwingOpenings {
    private val places = mutableMapOf<Any, Rectangle>()

    fun open(key: Any, place: Rectangle) {
        places[key] = place
    }

    fun close(key: Any) {
        places.remove(key)
    }

    fun isAt(
        x: Int,
        y: Int,
    ): Boolean = places.values.any { it.contains(x, y) }
}

private class SwingHolder(
    private val cover: SwingCover,
    private val openings: SwingOpenings?,
) : JPanel(BorderLayout()) {
    init {
        isOpaque = false
    }

    override fun contains(
        x: Int,
        y: Int,
    ): Boolean {
        return !cover.isCovered && openings?.isAt(x, y) != true && super.contains(x, y)
    }
}
