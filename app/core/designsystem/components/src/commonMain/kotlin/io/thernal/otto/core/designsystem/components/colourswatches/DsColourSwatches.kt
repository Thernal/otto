package io.thernal.otto.core.designsystem.components.colourswatches

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pipette
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.foundation.color.DsAccent
import io.thernal.otto.core.designsystem.foundation.color.DsAccents
import io.thernal.otto.core.designsystem.foundation.color.oklch
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The accent swatches and a last one, Custom, for any other hue: each is a round of its colour, and the chosen one
 * morphs into a rounded square with a tick. A [hue] that is none of the swatches' selects Custom. [names] says each
 * swatch's name aloud, [customName] the last one's.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DsColourSwatches(
    hue: Int,
    onSelect: (Int) -> Unit,
    onCustom: () -> Unit,
    names: Map<String, String>,
    customName: String,
    modifier: Modifier = Modifier,
    accents: List<DsAccent> = DsAccents,
) {
    val isCustom = accents.none { accent -> accent.hue == hue }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
    ) {
        accents.forEach { accent ->
            Swatch(
                color = swatchColor(accent.hue),
                isSelected = accent.hue == hue,
                name = names[accent.name] ?: accent.name,
                onClick = { onSelect(accent.hue) },
            )
        }
        Swatch(
            color = swatchColor(
                if (isCustom) {
                    hue
                } else {
                    CUSTOM_PREVIEW_HUE
                },
            ),
            isSelected = isCustom,
            name = customName,
            onClick = onCustom,
            glyph = Lucide.Pipette.takeIf { !isCustom },
        )
    }
}

@Composable
private fun Swatch(
    color: Color,
    isSelected: Boolean,
    name: String,
    onClick: () -> Unit,
    glyph: ImageVector? = null,
) {
    // The selected swatch is a rounded square: the corner shrinks from half the size to a quarter.
    val corner: Dp by animateDpAsState(
        targetValue = if (isSelected) {
            SIZE / SQUARE_DIVISOR
        } else {
            SIZE / 2
        },
        label = "swatchCorner",
    )
    Box(
        modifier = Modifier
            .size(SIZE)
            .background(color = color, shape = RoundedCornerShape(corner))
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        val icon = if (isSelected) {
            Lucide.Check
        } else {
            glyph
        }
        if (icon != null) {
            DsIcon(icon = icon, contentDescription = null, tint = Color.Black.copy(alpha = ICON_ALPHA))
        }
    }
}

/** The swatch is the accent at a fixed lightness and chroma, so every hue reads alike. */
private fun swatchColor(hue: Int): Color {
    return oklch(lightness = LIGHTNESS, chroma = CHROMA, hue = hue)
}

private val SIZE = 48.dp
private const val SQUARE_DIVISOR = 4
private const val LIGHTNESS = 0.78
private const val CHROMA = 0.15
private const val CUSTOM_PREVIEW_HUE = 200
private const val ICON_ALPHA = 0.7f

@DsPreview
@Composable
private fun Preview() {
    DsColourSwatches(hue = 255, onSelect = {}, onCustom = {}, names = emptyMap(), customName = "Custom")
}
