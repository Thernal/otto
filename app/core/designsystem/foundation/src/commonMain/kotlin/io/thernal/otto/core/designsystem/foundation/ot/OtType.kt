package io.thernal.otto.core.designsystem.foundation.ot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import otto.core.designsystem.foundation.generated.resources.Res
import otto.core.designsystem.foundation.generated.resources.inter
import otto.core.designsystem.foundation.generated.resources.jetbrains_mono
import org.jetbrains.compose.resources.Font

/**
 * The type of `tokens.css`: Inter for the interface (subset again with ə, ğ, ş and İ) and JetBrains Mono for code and
 * terminals. Sizes are `sp`, so the person's text size scales them, as `--font-scale` does in the design.
 *
 * Desk: small 12 on 16, body 13 on 18, read 14 on 22 (a chat, a file), code 12.5 on 20.
 * Phone: small 13 on 18, body 15 on 21, read 16 on 23, code 13 on 20.
 */
@Immutable
data class OtType(
    /** A count in a badge, a keycap. */
    val caption: TextStyle,
    /** Meta, a row's second line, a section's head, a button's word. */
    val small: TextStyle,
    /** A row, a page's text. */
    val body: TextStyle,
    /** A chat's text, a file being read. */
    val read: TextStyle,
    /** A section's or a card's title. */
    val lead: TextStyle,
    /** A dialog's or a page's title. */
    val title: TextStyle,
    val display: TextStyle,
    /** A terminal, a command, a branch. */
    val code: TextStyle,
    val text: FontFamily,
    val mono: FontFamily,
) {
    companion object {
        val Regular = FontWeight.W400
        val Medium = FontWeight.W500
        val Semibold = FontWeight.W600

        /** Numbers that keep their width, so a column of them stays put. */
        const val TABULAR = "tnum"
    }
}

/** Inter and JetBrains Mono, each a variable font read at the weights the design uses. */
@Composable
fun rememberOtFonts(): Pair<FontFamily, FontFamily> {
    val weights = listOf(OtType.Regular, OtType.Medium, OtType.Semibold, FontWeight.W700)
    val text = FontFamily(
        weights.map { weight ->
            Font(
                resource = Res.font.inter,
                weight = weight,
                variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
            )
        },
    )
    val mono = FontFamily(
        weights.map { weight ->
            Font(
                resource = Res.font.jetbrains_mono,
                weight = weight,
                variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
            )
        },
    )
    return text to mono
}

@Composable
fun rememberOtType(device: OtDevice): OtType {
    val (text, mono) = rememberOtFonts()
    return remember(device, text, mono) { otType(device = device, text = text, mono = mono) }
}

fun otType(
    device: OtDevice,
    text: FontFamily,
    mono: FontFamily,
): OtType {
    // A line keeps its whole height, the leading split above and below, as CSS lays a line out.
    val base = TextStyle(
        fontFamily = text,
        fontWeight = OtType.Regular,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    )
    fun style(
        size: TextUnit,
        line: TextUnit,
    ) = base.copy(fontSize = size, lineHeight = line)
    val isPhone = device == OtDevice.Phone
    return OtType(
        caption = style(size = 11.sp, line = 14.sp),
        small = if (isPhone) {
            style(size = 13.sp, line = 18.sp)
        } else {
            style(size = 12.sp, line = 16.sp)
        },
        body = if (isPhone) {
            style(size = 15.sp, line = 21.sp)
        } else {
            style(size = 13.sp, line = 18.sp)
        },
        read = if (isPhone) {
            style(size = 16.sp, line = 23.sp)
        } else {
            style(size = 14.sp, line = 22.sp)
        },
        lead = style(size = 15.sp, line = 20.sp).copy(fontWeight = OtType.Semibold),
        title = style(size = 20.sp, line = 26.sp).copy(fontWeight = OtType.Semibold),
        display = style(size = 24.sp, line = 31.sp).copy(fontWeight = OtType.Semibold),
        code = base.copy(
            fontFamily = mono,
            fontSize = if (isPhone) {
                13.sp
            } else {
                12.5.sp
            },
            lineHeight = 20.sp,
            fontFeatureSettings = "liga 0, calt 0",
        ),
        text = text,
        mono = mono,
    )
}
