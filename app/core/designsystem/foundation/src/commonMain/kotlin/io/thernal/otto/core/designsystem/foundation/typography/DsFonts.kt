package io.thernal.otto.core.designsystem.foundation.typography

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import otto.core.designsystem.foundation.generated.resources.Res
import otto.core.designsystem.foundation.generated.resources.jetbrains_mono
import org.jetbrains.compose.resources.Font

/**
 * The system's font (Roboto, San Francisco) for all text, as Material uses it, or the one the caller brings, and
 * JetBrains Mono for code. [poster] and [key] are the same family; they stay as names for what they set.
 */
@Immutable
data class DsFonts(
    val poster: FontFamily,
    val key: FontFamily,
    val text: FontFamily,
    val mono: FontFamily,
)

@Composable
internal fun dsFonts(
    weights: DsFontWeights,
    textFont: FontFamily?,
): DsFonts {
    val text = textFont ?: FontFamily.Default
    return DsFonts(
        poster = text,
        key = text,
        text = text,
        mono = FontFamily(
            listOf(weights.regular, weights.medium, weights.bold).map { weight ->
                Font(
                    resource = Res.font.jetbrains_mono,
                    weight = weight,
                    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
                )
            },
        ),
    )
}
