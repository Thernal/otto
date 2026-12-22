package io.thernal.otto.core.designsystem.components.ot

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import io.thernal.otto.core.designsystem.foundation.ot.OtColors

/**
 * A terminal's text with its colours, as a program drew it: ANSI's SGR sequences read into the design's sixteen colours;
 * every other escape is dropped. Plain text comes through as it is. A colour picked for another ground than [ground] (a
 * dark terminal's, on the light theme) is moved until it reads on it.
 */
fun ansiText(
    text: String,
    colors: OtColors,
    ground: Color = colors.background01,
): AnnotatedString = AnsiReader(text = text, pen = SgrPen(colors = colors, ground = ground)).read()

/** Reads a terminal's text once: plain runs, each in the pen's style as the escapes before it left it. */
private class AnsiReader(
    private val text: String,
    private val pen: SgrPen,
) {
    private val run = StringBuilder()
    private val out = AnnotatedString.Builder()

    fun read(): AnnotatedString {
        var i = 0
        while (i < text.length) {
            i = step(i)
        }
        push()
        return out.toAnnotatedString()
    }

    /** Reads what starts at [i]: a character, or a whole escape; where the next thing starts. */
    private fun step(i: Int): Int {
        val end = escapeEnd(text = text, at = i)
        if (end == null) {
            if (text[i] != '\r') {
                run.append(text[i])
            }
            return i + 1
        }
        if (end < 0) {
            return text.length
        }
        if (text[end] == 'm') {
            push()
            pen.apply(text.substring(startIndex = i + CSI_LENGTH, endIndex = end))
        }
        return end + 1
    }

    private fun push() {
        if (run.isNotEmpty()) {
            out.withStyle(pen.style()) { append(run.toString()) }
            run.clear()
        }
    }
}

/**
 * Where the escape at [at] ends: the index of a CSI sequence's final byte, or of a title's or a link's; for another
 * escape the byte after ESC, so it is left out; `-1` when a sequence runs to the end;
 * `null` for no escape.
 */
private fun escapeEnd(
    text: String,
    at: Int,
): Int? {
    if (text[at] != ESC) {
        return null
    }
    if (text.getOrNull(at + 1) == ']') {
        return text.indexOfAny(chars = charArrayOf(BELL, '\\'), startIndex = at)
    }
    if (text.getOrNull(at + 1) != '[') {
        return (at + 1).coerceAtMost(text.length - 1)
    }
    var j = at + CSI_LENGTH
    while (j < text.length && text[j] !in CSI_FINAL) {
        j++
    }
    return if (j < text.length) {
        j
    } else {
        -1
    }
}

/** The pen an SGR sequence moves: the colours and marks of what is written next. */
private class SgrPen(
    private val colors: OtColors,
    private val ground: Color,
) {
    private var fg: Color? = null
    private var bg: Color? = null
    private var isBold = false
    private var isDim = false
    private var isItalic = false
    private var isUnder = false
    private var isInverse = false

    fun style(): SpanStyle {
        val under = if (isInverse) {
            fg ?: colors.content02
        } else {
            bg
        }
        val ink = when {
            isInverse -> bg ?: ground
            isBold && fg == null && !isDim -> colors.content01
            else -> fg ?: colors.content02
        }
        val on = under ?: ground
        val readable = ink.readableOn(ground = on, isPainted = under != null)
        return SpanStyle(
            color = if (isDim) {
                lerp(start = on, stop = readable, fraction = DIM)
            } else {
                readable
            },
            background = under ?: Color.Unspecified,
            fontWeight = FontWeight.SemiBold.takeIf { isBold },
            fontStyle = FontStyle.Italic.takeIf { isItalic },
            textDecoration = TextDecoration.Underline.takeIf { isUnder },
        )
    }

    /** Moves the pen by the parameters of one sequence, `1;38;5;208` for one. */
    fun apply(parameters: String) {
        val codes = parameters.split(';').map { it.toIntOrNull() ?: 0 }
        var k = 0
        while (k < codes.size) {
            val code = codes[k]
            k += if (code == SGR_FG_EXTENDED || code == SGR_BG_EXTENDED) {
                extended(code = code, rest = codes.drop(k + 1))
            } else {
                plain(code)
                1
            }
        }
    }

    private fun plain(code: Int) {
        when (code) {
            SGR_RESET -> reset()

            SGR_BOLD -> isBold = true

            SGR_DIM -> isDim = true

            SGR_ITALIC -> isItalic = true

            SGR_UNDERLINE -> isUnder = true

            SGR_INVERSE -> isInverse = true

            SGR_NORMAL -> {
                isBold = false
                isDim = false
            }

            SGR_NO_ITALIC -> isItalic = false

            SGR_NO_UNDERLINE -> isUnder = false

            SGR_NO_INVERSE -> isInverse = false

            SGR_FG_DEFAULT -> fg = null

            SGR_BG_DEFAULT -> bg = null

            in SGR_FG -> fg = colors.ansi.getOrNull(code - SGR_FG.first)

            in SGR_BG -> bg = colors.ansi.getOrNull(code - SGR_BG.first)

            in SGR_FG_BRIGHT -> fg = colors.ansi.getOrNull(code - SGR_FG_BRIGHT.first + BRIGHT)

            in SGR_BG_BRIGHT -> bg = colors.ansi.getOrNull(code - SGR_BG_BRIGHT.first + BRIGHT)
        }
    }

    /** `38;5;n`, `38;2;r;g;b` and their `48` backgrounds; how many codes it took. */
    private fun extended(
        code: Int,
        rest: List<Int>,
    ): Int {
        val (picked, taken) = when (rest.firstOrNull()) {
            EXTENDED_256 -> rest.getOrNull(1)?.let(::color256) to 2

            EXTENDED_RGB -> Color(
                red = rest.getOrElse(1) { 0 },
                green = rest.getOrElse(2) { 0 },
                blue = rest.getOrElse(RGB_BLUE) { 0 },
            ) to RGB_TAKEN

            else -> null to 0
        }
        if (code == SGR_FG_EXTENDED) {
            fg = picked
        } else {
            bg = picked
        }
        return 1 + taken
    }

    private fun reset() {
        fg = null
        bg = null
        isBold = false
        isDim = false
        isItalic = false
        isUnder = false
        isInverse = false
    }

    /** xterm's 256: the sixteen, a 6×6×6 cube, then 24 greys. */
    private fun color256(n: Int): Color? = when {
        n < CUBE_START -> colors.ansi.getOrNull(n)

        n < GREY_START -> {
            val v = n - CUBE_START
            Color(
                red = cubeStep(v / (CUBE_SIDE * CUBE_SIDE)),
                green = cubeStep(v / CUBE_SIDE % CUBE_SIDE),
                blue = cubeStep(v % CUBE_SIDE),
            )
        }

        else -> (GREY_FIRST + (n - GREY_START) * GREY_STEP).let { grey -> Color(red = grey, green = grey, blue = grey) }
    }

    private fun cubeStep(index: Int): Int = if (index == 0) {
        0
    } else {
        CUBE_FIRST + (index - 1) * CUBE_STEP
    }
}

/** The colour, moved toward black or white until it reads on [ground]; as it is when it does. */
private fun Color.readableOn(
    ground: Color,
    isPainted: Boolean,
): Color {
    val toward = if (ground.luminance() > MIDDLE) {
        Color.Black
    } else {
        Color.White
    }
    val reads = if (isPainted) {
        READS_PAINTED
    } else {
        READS
    }
    var color = this
    var step = 0
    while (step < STEPS && contrast(one = color, other = ground) < reads) {
        step++
        color = lerp(start = this, stop = toward, fraction = step.toFloat() / STEPS)
    }
    return color
}

/** WCAG's contrast of two colours, 1 to 21. */
private fun contrast(
    one: Color,
    other: Color,
): Float {
    val (low, high) = listOf(one.luminance(), other.luminance()).sorted()
    return (high + GLARE) / (low + GLARE)
}

private const val ESC = '\u001b'
private const val BELL = '\u0007'

/** How much of a colour is left when it is dimmed. */
private const val DIM = 0.6f

/** The luminance at which black and white read the same on a ground. */
private const val MIDDLE = 0.18f

/** The least contrast a program's colour keeps, as the desktop's terminals do. */
private const val READS = 3f

/** On a painted stretch, which the theme's own ink was not picked for. */
private const val READS_PAINTED = 4.5f
private const val GLARE = 0.05f
private const val STEPS = 10
private const val CSI_LENGTH = 2
private val CSI_FINAL = '@'..'~'
private const val SGR_RESET = 0
private const val SGR_BOLD = 1
private const val SGR_DIM = 2
private const val SGR_ITALIC = 3
private const val SGR_UNDERLINE = 4
private const val SGR_INVERSE = 7
private const val SGR_NORMAL = 22
private const val SGR_NO_ITALIC = 23
private const val SGR_NO_UNDERLINE = 24
private const val SGR_NO_INVERSE = 27
private val SGR_FG = 30..37
private const val SGR_FG_EXTENDED = 38
private const val SGR_FG_DEFAULT = 39
private val SGR_BG = 40..47
private const val SGR_BG_EXTENDED = 48
private const val SGR_BG_DEFAULT = 49
private val SGR_FG_BRIGHT = 90..97
private val SGR_BG_BRIGHT = 100..107
private const val BRIGHT = 8
private const val EXTENDED_256 = 5
private const val EXTENDED_RGB = 2
private const val RGB_BLUE = 3
private const val RGB_TAKEN = 4
private const val CUBE_START = 16
private const val GREY_START = 232
private const val CUBE_SIDE = 6
private const val CUBE_FIRST = 95
private const val CUBE_STEP = 40
private const val GREY_FIRST = 8
private const val GREY_STEP = 10
