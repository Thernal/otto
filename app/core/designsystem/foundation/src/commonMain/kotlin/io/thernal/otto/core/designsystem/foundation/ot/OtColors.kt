package io.thernal.otto.core.designsystem.foundation.ot

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Otto's colours: Linear, as Artoo draws it — the design's `design-system/foundation/tokens.css`, its dark block and its
 * light one, value for value, the dark with Otto's own contrast. Grey on grey, one indigo; colour goes only on what waits on the owner ([warning]) or
 * failed ([danger]), and done said as words ([successText]).
 *
 * An overlay is [overlayBase] (white in the dark, black in the light) at a percent, as the tokens number them:
 * [overlay] `(5)` is `--overlay-05`. A tint is a hue at a percent: [tint].
 */
@Immutable
data class OtColors(
    val isDark: Boolean,
    /** The ground: the window behind the left column. */
    val background01: Color,
    /** A page: the middle of the window, a terminal. */
    val background02: Color,
    /** A card or a block raised on the page; a field. */
    val background03: Color,
    /** What floats: a menu, a tooltip, a toast. */
    val background04: Color,
    /** A hover card; a question's card on the phone. */
    val background05: Color,
    /** A dialog laid over the page. */
    val background06: Color,
    /** A chip on what floats. */
    val background07: Color,
    /** A title, a name, what is chosen. */
    val content01: Color,
    /** Body: a row's text, what is said. */
    val content02: Color,
    val content03: Color,
    val content04: Color,
    /** Secondary: labels, glyphs, meta. */
    val content05: Color,
    /** Quiet: on the page and the ground only. */
    val content06: Color,
    val contentOnAccent: Color,
    /** A hairline that parts a page. */
    val border01: Color,
    /** A control's edge. */
    val border02: Color,
    /** The ring of what floats. */
    val border03: Color,
    val overlayBase: Color,
    val underlay25: Color,
    val underlay35: Color,
    val underlay94: Color,
    /** The primary button, a switch on, a ticked box. */
    val interactive01: Color,
    val interactive02: Color,
    /** A link. */
    val interactive03: Color,
    val interactive04: Color,
    val interactive05: Color,
    val focusRing: Color,
    val success: Color,
    /** Done, as words; a line added. */
    val successText: Color,
    val successFill: Color,
    /** Failed; what destroys. */
    val danger: Color,
    val dangerText: Color,
    val dangerFill: Color,
    val attention: Color,
    val attentionText: Color,
    /** Needs the person: a permission, a question, a meter from 85 %. */
    val warning: Color,
    val info: Color,
    val infoText: Color,

    /** What the owner put off: a violet no state of an agent has. */
    val later: Color,
    /** The sixteen colours a program asks for: black, red, green, yellow, blue, magenta, cyan, white, then bright. */
    val ansi: List<Color>,
    val scrim: Color,
    /** The shadow under what floats. */
    val shadow: Color,
) {
    val overlay02: Color get() = overlay(2)
    val overlay03: Color get() = overlay(3)
    val overlay04: Color get() = overlay(4)
    val overlay05: Color get() = overlay(5)
    val overlay06: Color get() = overlay(6)
    val overlay07: Color get() = overlay(7)
    val overlay08: Color get() = overlay(8)
    val overlay10: Color get() = overlay(10)
    val overlay25: Color get() = overlay(25)

    /** White (dark) or black (light) at [percent]: `--overlay-NN`. */
    fun overlay(percent: Int): Color = overlayBase.copy(alpha = percent / 100f)

    /** [color] at [percent], over whatever it lies on: `--tint-<hue>-NN`. */
    fun tint(
        color: Color,
        percent: Int,
    ): Color = color.copy(alpha = color.alpha * percent / 100f)
}

/**
 * Linear's dark block with Otto's own contrast over it (tokens.css, Otto's layer): titles off pure white and the words
 * under them nearer, the page a step off the ground, and the status hues near one loudness, so yellow no longer
 * outshines red.
 */
val OtDark = OtColors(
    isDark = true,
    background01 = Color(0xFF0C0D0F),
    background02 = Color(0xFF18191B),
    background03 = Color(0xFF1D1E20),
    background04 = Color(0xFF232427),
    background05 = Color(0xFF28292B),
    background06 = Color(0xFF202224),
    background07 = Color(0xFF323336),
    content01 = Color(0xFFE5E6E9),
    content02 = Color(0xFFC9CCD3),
    content03 = Color(0xFFACAFB6),
    content04 = Color(0xFFA6A9B0),
    content05 = Color(0xFF9CA0A8),
    content06 = Color(0xFF8B8F97),
    contentOnAccent = Color(0xFFFFFFFF),
    border01 = Color(0x17FFFFFF),
    border02 = Color(0x24FFFFFF),
    border03 = Color(0x1FFFFFFF),
    overlayBase = Color(0xFFFFFFFF),
    underlay25 = Color(0x40000000),
    underlay35 = Color(0x59000000),
    underlay94 = Color(0xF0000000),
    interactive01 = Color(0xFF5E6AD2),
    interactive02 = Color(0xFF7C86F0),
    interactive03 = Color(0xFF8F9BFF),
    interactive04 = Color(0xFF8A8FFF),
    interactive05 = Color(0xFFC3C8FF),
    focusRing = Color(0xFF8A8FFF),
    success = Color(0xFF57BE88),
    successText = Color(0xFF74CF9D),
    successFill = Color(0xFF28865B),
    danger = Color(0xFFF37573),
    dangerText = Color(0xFFF48682),
    dangerFill = Color(0xFFC9363C),
    attention = Color(0xFFDEB453),
    attentionText = Color(0xFFE4BF72),
    warning = Color(0xFFF09A53),
    info = Color(0xFF63ADF6),
    infoText = Color(0xFF95BDF8),
    later = Color(0xFFC88CF0),
    ansi = listOf(
        Color(0xFF3B3D41), Color(0xFFF37573), Color(0xFF57BE88), Color(0xFFDEB453),
        Color(0xFF63ADF6), Color(0xFFC88CF0), Color(0xFF4FC1C9), Color(0xFFC9CCD3),
        Color(0xFF9CA0A8), Color(0xFFFF8585), Color(0xFF74CF9D), Color(0xFFF0D186),
        Color(0xFF8FC5FF), Color(0xFFDEB3FF), Color(0xFF8EE2E8), Color(0xFFE5E6E9),
    ),
    scrim = Color(0x8C000000),
    shadow = Color(0x80000000),
)

/** Linear's light block: every colour's light value, the roles kept. */
val OtLight = OtColors(
    isDark = false,
    background01 = Color(0xFFF4F5F7),
    background02 = Color(0xFFFCFCFD),
    background03 = Color(0xFFFFFFFF),
    background04 = Color(0xFFFFFFFF),
    background05 = Color(0xFFFFFFFF),
    background06 = Color(0xFFF9F9FB),
    background07 = Color(0xFFECEEF1),
    content01 = Color(0xFF1C1D21),
    content02 = Color(0xFF3B3E46),
    content03 = Color(0xFF555963),
    content04 = Color(0xFF5C606A),
    content05 = Color(0xFF646872),
    content06 = Color(0xFF6B6F78),
    contentOnAccent = Color(0xFFFFFFFF),
    border01 = Color(0x12000000),
    border02 = Color(0x21000000),
    border03 = Color(0x17000000),
    overlayBase = Color(0xFF000000),
    underlay25 = Color(0x0A000000),
    underlay35 = Color(0x2E000000),
    underlay94 = Color(0xE6000000),
    interactive01 = Color(0xFF5E6AD2),
    interactive02 = Color(0xFF4F5BC6),
    interactive03 = Color(0xFF4652C0),
    interactive04 = Color(0xFF525DCB),
    interactive05 = Color(0xFF3C45A3),
    focusRing = Color(0xFF5E6AD2),
    success = Color(0xFF1A764B),
    successText = Color(0xFF17713F),
    successFill = Color(0xFF28865B),
    danger = Color(0xFFC42E34),
    dangerText = Color(0xFFB8262C),
    dangerFill = Color(0xFFC9363C),
    attention = Color(0xFF856200),
    attentionText = Color(0xFF7A5A00),
    warning = Color(0xFFA65109),
    info = Color(0xFF1A69BE),
    infoText = Color(0xFF165EAD),
    later = Color(0xFF9A3CB0),
    ansi = listOf(
        Color(0xFF1C1D21), Color(0xFFC42B31), Color(0xFF1F7A4D), Color(0xFF8A6200),
        Color(0xFF1A66C2), Color(0xFF9A3CB0), Color(0xFF0E7680), Color(0xFF6B6F78),
        Color(0xFF565A63), Color(0xFFA3222A), Color(0xFF17663F), Color(0xFF6F4F00),
        Color(0xFF134F99), Color(0xFF7D2E91), Color(0xFF0A5F67), Color(0xFF9CA0A8),
    ),
    scrim = Color(0x40000000),
    shadow = Color(0x1F000000),
)
