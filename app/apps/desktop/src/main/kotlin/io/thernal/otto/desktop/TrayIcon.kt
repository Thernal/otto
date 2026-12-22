package io.thernal.otto.desktop

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import io.thernal.otto.core.daemon.HostOs
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage

/**
 * The menu-bar or tray icon: Otto's disc, and the needs-you count drawn into it while something waits. A Mac's menu bar
 * takes the dark disc; elsewhere a tray may be dark itself, so the disc is yellow with a dark dot.
 */
fun trayImage(count: Int, os: HostOs = HostOs.current): BufferedImage {
    val isMac = os == HostOs.MacOs
    val image = BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB)
    val graphics = image.createGraphics()
    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    graphics.color = when {
        count > 0 -> AMBER
        isMac -> INK
        else -> YELLOW
    }
    graphics.fillOval(MARGIN, MARGIN, SIZE - 2 * MARGIN, SIZE - 2 * MARGIN)
    if (count > 0) {
        val label = if (count > MAX) "$MAX+" else count.toString()
        graphics.color = Color.WHITE
        graphics.font = Font(Font.SANS_SERIF, Font.BOLD, if (label.length > 1) SMALL_TEXT else TEXT)
        val metrics = graphics.fontMetrics
        graphics.drawString(label, (SIZE - metrics.stringWidth(label)) / 2, (SIZE + metrics.ascent - metrics.descent) / 2)
    } else {
        graphics.color = if (isMac) YELLOW else INK
        graphics.fillOval(SIZE / 2 - DOT, SIZE / 2 - DOT, 2 * DOT, 2 * DOT)
    }
    graphics.dispose()
    return image
}

/** [trayImage] as a painter. */
fun trayIcon(count: Int): Painter = BitmapPainter(trayImage(count).toComposeImageBitmap())

private const val SIZE = 64
private const val MARGIN = 4
private const val DOT = 10
private const val MAX = 99
private const val TEXT = 40
private const val SMALL_TEXT = 28
private val INK = Color(0x11, 0x11, 0x16)
private val YELLOW = Color(0xFF, 0xD6, 0x0A)
private val AMBER = Color(0x8A, 0x4B, 0x00)
