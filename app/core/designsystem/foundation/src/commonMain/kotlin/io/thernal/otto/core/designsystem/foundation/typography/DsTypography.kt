package io.thernal.otto.core.designsystem.foundation.typography

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * Material 3's type scale in the system font: [poster] to [heading] are its display, headline and title steps,
 * the text steps its body and label ones, [code] the mono. [codeInline] is a command inside a sentence: the mono
 * a little smaller than the text around it (a flat scale sets it at 13 sp). No style is tracked: the design sets no
 * letter spacing, so the text is as wide as the system font draws it. [labelNum] and [captionNum] are tabular figures, for a number that
 * changes in place (an age, a count) so the line never reflows. All of it grows with the system font scale.
 */
@Immutable
data class DsTypography(
    val poster: TextStyle,
    val display: TextStyle,
    val headline: TextStyle,
    val title: TextStyle,
    val heading: TextStyle,
    val bodyLg: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val labelNum: TextStyle,
    val caption: TextStyle,
    val captionNum: TextStyle,
    val micro: TextStyle,
    val code: TextStyle,
    val codeInline: SpanStyle,
    val fonts: DsFonts,
    val weights: DsFontWeights,
    val letterSpacing: DsLetterSpacing,
)

val LocalDsTypography = staticCompositionLocalOf<DsTypography> {
    error("No DsTypography: wrap the content in DsThemeProvider")
}

@Composable
internal fun rememberDsTypography(
    textFont: FontFamily?,
    isFlat: Boolean,
): DsTypography {
    val weights = remember { DsFontWeights() }
    val letterSpacing = remember { DsLetterSpacing() }
    val fonts = dsFonts(weights = weights, textFont = textFont)
    return remember(fonts, isFlat) {
        // A line keeps its whole height, the leading split above and below, as the design's CSS lays a line out;
        // Compose's default trims the first line's top and the last line's bottom.
        val text = TextStyle(
            fontFamily = fonts.text,
            fontWeight = weights.regular,
            lineHeightStyle = LineHeightStyle(
                alignment = LineHeightStyle.Alignment.Center,
                trim = LineHeightStyle.Trim.None,
            ),
        )
        val label = text.copy(fontSize = 14.sp, lineHeight = 20.sp)
        val caption = text.copy(fontSize = 12.sp, lineHeight = 16.sp)
        DsTypography(
            poster = text.copy(fontSize = 45.sp, lineHeight = 52.sp),
            display = text.copy(fontSize = 36.sp, lineHeight = 44.sp),
            headline = text.copy(fontSize = 24.sp, lineHeight = 32.sp),
            title = text.copy(fontSize = 22.sp, lineHeight = 28.sp),
            heading = text.copy(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = weights.medium),
            bodyLg = text.copy(fontSize = 16.sp, lineHeight = 24.sp),
            body = text.copy(fontSize = 15.sp, lineHeight = 22.sp),
            label = label,
            labelNum = label.copy(fontFeatureSettings = TABULAR),
            caption = caption,
            captionNum = caption.copy(fontFeatureSettings = TABULAR),
            micro = caption.copy(fontSize = 11.sp, lineHeight = 14.sp),
            code = text.copy(fontFamily = fonts.mono, fontSize = 13.sp, lineHeight = 20.sp),
            codeInline = SpanStyle(
                fontFamily = fonts.mono,
                fontSize = if (isFlat) {
                    CODE_INLINE_FLAT.sp
                } else {
                    CODE_INLINE.em
                },
            ),
            fonts = fonts,
            weights = weights,
            letterSpacing = letterSpacing,
        )
    }
}

/** Material's own scale for Material's components: the defaults in the system font, untracked like the app's. */
internal fun materialTypography(typography: DsTypography): Typography {
    val flat = Typography().run {
        copy(
            displayLarge = displayLarge.untracked(),
            displayMedium = displayMedium.untracked(),
            displaySmall = displaySmall.untracked(),
            headlineLarge = headlineLarge.untracked(),
            headlineMedium = headlineMedium.untracked(),
            headlineSmall = headlineSmall.untracked(),
            titleLarge = titleLarge.untracked(),
            titleMedium = titleMedium.untracked(),
            titleSmall = titleSmall.untracked(),
            labelLarge = labelLarge.untracked(),
            labelMedium = labelMedium.untracked(),
            labelSmall = labelSmall.untracked(),
            bodySmall = bodySmall.untracked(),
        )
    }
    return flat.copy(
        bodyLarge = flat.bodyLarge.copy(fontFamily = typography.fonts.text, letterSpacing = 0.sp),
        bodyMedium = typography.body,
    )
}

private fun TextStyle.untracked(): TextStyle = copy(letterSpacing = 0.sp)

private const val CODE_INLINE = 0.92f
private const val CODE_INLINE_FLAT = 13f
private const val TABULAR = "tnum"
