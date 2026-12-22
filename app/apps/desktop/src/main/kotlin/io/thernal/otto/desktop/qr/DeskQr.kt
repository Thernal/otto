package io.thernal.otto.desktop.qr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

/** The QR code of [text], black on white with its quiet zone, [size] square — a phone's camera needs the contrast, not the theme. */
@Composable
fun DeskQr(text: String, size: Dp, modifier: Modifier = Modifier) {
    val code = remember(text) { QrCode.of(text) }
    Canvas(modifier = modifier.size(size).semantics { contentDescription = "QR code to pair a phone" }) {
        val modules = code.size + 2 * QUIET
        val cell = this.size.minDimension / modules
        drawRect(Color.White)
        for (y in 0 until code.size) {
            for (x in 0 until code.size) {
                if (code.isDark(x, y)) {
                    drawRect(
                        Color.Black,
                        topLeft = Offset((x + QUIET) * cell, (y + QUIET) * cell),
                        size = Size(cell + OVERLAP, cell + OVERLAP),
                    )
                }
            }
        }
    }
}

private const val QUIET = 2
private const val OVERLAP = 0.5f
