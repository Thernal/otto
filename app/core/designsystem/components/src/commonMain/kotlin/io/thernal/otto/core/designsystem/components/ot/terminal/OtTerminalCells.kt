package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/** One cell of the mono face at a text size, in pixels. */
@Immutable
internal data class OtTerminalCell(
    val width: Float,
    val height: Float,
)

/**
 * What is drawn over a row at the cursor: [back] cells emptied, then [typed], what went out and is not back yet, then the
 * cursor itself.
 */
@Immutable
internal data class OtTerminalCursorState(
    val column: Int,
    val typed: String,
    val back: Int,
    val isFocused: Boolean,
)

/** The mono face for a terminal: its own line height, so that the boxes it draws join from line to line. */
internal fun terminalStyle(
    code: TextStyle,
    size: TextUnit,
): TextStyle = code.copy(fontSize = size, lineHeight = TextUnit.Unspecified, letterSpacing = TextUnit.Unspecified)

@Composable
internal fun rememberTerminalCell(style: TextStyle): OtTerminalCell {
    val measurer = rememberTextMeasurer()
    return remember(style, measurer) {
        // Over many, so that the width keeps its fraction.
        val measured = measurer.measure(text = "M".repeat(MEASURED), style = style)
        OtTerminalCell(width = measured.size.width.toFloat() / MEASURED, height = ceil(measured.size.height.toFloat()))
    }
}

/**
 * A terminal's line, every character in its cell. The text itself lies over the drawing unseen: it is what a long press
 * selects and copies, and what is read aloud.
 */
@Composable
internal fun OtTerminalLine(
    row: OtTerminalRow,
    columns: Int,
    cell: OtTerminalCell,
    style: TextStyle,
    cursor: OtTerminalCursorState?,
    colors: OtTerminalColors,
    modifier: Modifier = Modifier,
    mark: OtTerminalMarkStyle? = null,
) {
    val measurer = rememberTextMeasurer(cacheSize = CACHE)
    val density = LocalDensity.current
    val (width, height) = with(density) { (cell.width * columns).toDp() to cell.height.toDp() }
    BasicText(
        text = row.plain,
        style = style.copy(color = Color.Transparent),
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .width(width)
            .height(height)
            .drawWithCache {
                val text = measurer.measure(text = row.text, style = style, softWrap = false, maxLines = 1)
                val fitted = row.fitted.map { glyph -> glyph to measurer.glyph(glyph = glyph, style = style) }
                val typed = cursor?.typed?.takeIf { it.isNotEmpty() }?.let { typed ->
                    measurer.measure(
                        text = typed,
                        style = style.copy(color = colors.typed),
                        softWrap = false,
                        maxLines = 1,
                    )
                }
                val sign = mark?.sign?.let { sign ->
                    measurer.measure(text = sign, style = style.copy(color = mark.ink), softWrap = false, maxLines = 1)
                }
                onDrawBehind {
                    row.grounds.forEach { ground ->
                        drawRect(
                            color = ground.color,
                            topLeft = Offset(x = ground.column * cell.width, y = 0f),
                            // A hair over, so that two stretches side by side leave no seam.
                            size = Size(width = ground.cells * cell.width + SEAM, height = size.height),
                        )
                    }
                    drawText(text)
                    fitted.forEach { (glyph, layout) -> drawFitted(glyph = glyph, layout = layout, cell = cell) }
                    if (cursor != null) {
                        drawCursor(cursor = cursor, typed = typed, cell = cell, colors = colors)
                    }
                    if (mark != null) {
                        drawMark(mark = mark, sign = sign, cell = cell, colors = colors)
                    }
                }
            },
    )
}

/** The row washed in the mark's colour, or gone back; its sign takes the first cell, whatever is in it. */
private fun DrawScope.drawMark(
    mark: OtTerminalMarkStyle,
    sign: TextLayoutResult?,
    cell: OtTerminalCell,
    colors: OtTerminalColors,
) {
    if (sign != null) {
        drawRect(color = colors.ground, size = Size(width = cell.width, height = size.height))
    }
    drawRect(color = mark.wash)
    if (sign != null) {
        drawText(sign)
    }
}

private fun TextMeasurer.glyph(
    glyph: OtTerminalRow.Fitted,
    style: TextStyle,
): TextLayoutResult {
    return measure(text = glyph.text, style = style.merge(glyph.style), softWrap = false, maxLines = 1)
}

/** Another face's character: in the middle of its cells, made smaller when it is larger than they are. */
private fun DrawScope.drawFitted(
    glyph: OtTerminalRow.Fitted,
    layout: TextLayoutResult,
    cell: OtTerminalCell,
) {
    val room = glyph.cells * cell.width
    val (width, height) = layout.size.width.toFloat() to layout.size.height.toFloat()
    if (width <= 0f || height <= 0f) {
        return
    }
    val scale = min(1f, min(room / width, cell.height / height))
    withTransform({
        translate(
            left = glyph.column * cell.width + (room - width * scale) / 2,
            top = (cell.height - height * scale) / 2,
        )
        scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
    }) {
        drawText(layout)
    }
}

/** A block while the keyboard types here, its outline else. */
private fun DrawScope.drawCursor(
    cursor: OtTerminalCursorState,
    typed: TextLayoutResult?,
    cell: OtTerminalCell,
    colors: OtTerminalColors,
) {
    var left = cursor.column * cell.width
    if (typed != null || cursor.back > 0) {
        val cells = max(cursor.typed.length, cursor.back) + 1
        drawRect(
            color = colors.ground,
            topLeft = Offset(x = left, y = 0f),
            size = Size(width = cells * cell.width, height = size.height),
        )
    }
    if (typed != null) {
        drawText(textLayoutResult = typed, topLeft = Offset(x = left, y = 0f))
        left += cursor.typed.length * cell.width
    }
    val block = Size(width = cell.width, height = cell.height)
    if (cursor.isFocused) {
        drawRect(color = colors.cursor, topLeft = Offset(x = left, y = 0f), size = block, alpha = CURSOR)
    } else {
        drawRect(
            color = colors.cursor,
            topLeft = Offset(x = left, y = 0f),
            size = block,
            alpha = CURSOR,
            style = Stroke(LINE),
        )
    }
}

private const val MEASURED = 100
private const val CACHE = 32
private const val SEAM = 0.5f
private const val LINE = 2f

/** The character under the cursor is read through it. */
private const val CURSOR = 0.6f
