package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

/**
 * A terminal's line laid out in cells: [text] is what the mono face draws in one go, a blank for every cell another
 * face's character takes; those are in [fitted], each drawn into its own cells. [grounds] are the painted stretches.
 * [plain] is the line as it is copied.
 */
@Immutable
internal data class OtTerminalRow(
    val plain: String,
    val text: AnnotatedString,
    val fitted: List<Fitted>,
    val grounds: List<Ground>,
) {
    data class Fitted(
        val column: Int,
        val cells: Int,
        val text: String,
        val style: SpanStyle,
    )

    data class Ground(
        val column: Int,
        val cells: Int,
        val color: Color,
    )
}

/** How many cells before [column] hold what can be taken back: those after the prompt, or after the line's indent. */
internal fun OtTerminalRow.writtenBefore(column: Int): Int {
    val cells = StringBuilder(text.text.padEnd(column))
    fitted.forEach { glyph -> cells.set(index = glyph.column, value = glyph.text.first()) }
    val line = cells.substring(0, column)
    val start = Prompt.find(line)?.range?.last?.plus(1) ?: line.indexOfFirst { char -> !char.isBlankCell() }
    return if (start < 0) {
        0
    } else {
        column - start
    }
}

private fun Char.isBlankCell(): Boolean = this == ' ' || this == NO_BREAK

private const val NO_BREAK = '\u00a0'

/** A shell's or Claude Code's prompt: its sign and the blank after it. */
private val Prompt = Regex("^.*?[❯›>$%#][ \u00a0]")

/** The lines of [styled], a terminal's text with its colours, each in cells. */
internal fun terminalRows(styled: AnnotatedString): List<OtTerminalRow> {
    val rows = mutableListOf<OtTerminalRow>()
    var from = 0
    while (from <= styled.length) {
        val to = styled.text.indexOf(char = '\n', startIndex = from).let { end ->
            if (end < 0) {
                styled.length
            } else {
                end
            }
        }
        rows += terminalRow(styled.subSequence(startIndex = from, endIndex = to))
        from = to + 1
    }
    return rows
}

private fun terminalRow(line: AnnotatedString): OtTerminalRow {
    val fitted = mutableListOf<OtTerminalRow.Fitted>()
    val grounds = mutableListOf<OtTerminalRow.Ground>()
    var column = 0
    val text = buildAnnotatedString {
        // A run for each stretch of one style; the reader makes them one after the other, without gaps.
        line.runs().forEach { (range, style) ->
            val start = column
            val drawn = StringBuilder()
            var i = range.first
            while (i <= range.last) {
                val codePoint = line.text.terminalCodePointAt(i)
                val glyph = terminalGlyph(codePoint)
                if (glyph.isMono) {
                    drawn.append(glyph.drawn)
                } else {
                    fitted += OtTerminalRow.Fitted(
                        column = column,
                        cells = glyph.cells,
                        text = glyph.drawn,
                        style = style,
                    )
                    repeat(glyph.cells) { drawn.append(' ') }
                }
                column += glyph.cells
                i += terminalLength(codePoint)
            }
            if (style.background != Color.Unspecified) {
                grounds += OtTerminalRow.Ground(column = start, cells = column - start, color = style.background)
            }
            withStyle(style.copy(background = Color.Unspecified)) { append(drawn.toString()) }
        }
    }
    return OtTerminalRow(plain = line.text, text = text, fitted = fitted, grounds = grounds)
}

/** The line's stretches with the style of each; a stretch no style covers is plain. */
private fun AnnotatedString.runs(): List<Pair<IntRange, SpanStyle>> {
    val runs = mutableListOf<Pair<IntRange, SpanStyle>>()
    var at = 0
    spanStyles.sortedBy { span -> span.start }.forEach { span ->
        if (span.start > at) {
            runs += at until span.start to SpanStyle()
        }
        if (span.end > span.start) {
            runs += span.start until span.end to span.item
            at = span.end
        }
    }
    if (at < length) {
        runs += at until length to SpanStyle()
    }
    return runs
}
