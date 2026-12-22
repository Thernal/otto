package io.thernal.otto.core.designsystem.components.button

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.PreviewParameter
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.preview.DsIconButtonPreviewProvider
import io.thernal.otto.core.designsystem.components.button.size.large
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.spinner.DsSpinner
import io.thernal.otto.core.designsystem.components.tooltip.DsTooltip
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Material's icon button: a round button whose glyph is the label; a quiet one has no container and draws its glyph
 * in the ink (content-02), not the accent — colour on a key is kept for what it means. A press-and-hold
 * (touch) or a hover (pointer) shows [tooltip], the spoken name unless another is given, `null` for none. At
 * [DsDensity.Desk] it is the pointer's 32 dp, whatever its [size]. While [isBusy] the glyph is unseen, a spinner turns
 * in its place and a press is not taken.
 */
@Composable
fun DsIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasis: DsButtonEmphasis = DsButtonEmphasis.primary,
    size: DsButtonSize = DsButtonSize.large,
    enabled: Boolean = true,
    density: DsDensity = DsDensity.Touch,
    tooltip: String? = contentDescription,
    isBusy: Boolean = false,
) {
    val side = when (density) {
        DsDensity.Touch -> size.side
        DsDensity.Desk -> DsTheme.frame.keyDesk
    }
    val glyph = when (density) {
        DsDensity.Touch -> size.icon
        DsDensity.Desk -> DsTheme.size.iconMd
    }
    val glyphAlpha = if (isBusy) {
        0f
    } else {
        1f
    }
    val quiet = DsButtonEmphasis.quiet
    val inked = if (emphasis == quiet) {
        quiet.copy(content = DsTheme.colors.content02)
    } else {
        emphasis
    }
    val key = @Composable { keyModifier: Modifier ->
        DsKey(
            onClick = {
                if (!isBusy) {
                    onClick()
                }
            },
            emphasis = inked,
            shape = DsTheme.rounding.radiusPill,
            enabled = enabled,
            modifier = keyModifier.size(side),
        ) {
            DsIcon(
                icon = icon,
                contentDescription = contentDescription,
                size = glyph,
                stroke = size.iconStroke,
                modifier = Modifier.alpha(glyphAlpha),
            )
            if (isBusy) {
                DsSpinner(color = inked.content)
            }
        }
    }

    if (tooltip == null) {
        key(modifier)
        return
    }
    DsTooltip(text = tooltip, modifier = modifier) {
        key(Modifier)
    }
}

@DsPreview
@Composable
private fun Preview(@PreviewParameter(DsIconButtonPreviewProvider::class) density: DsDensity) {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        DsIconButton(
            icon = Lucide.X,
            contentDescription = "Deny",
            onClick = {},
            emphasis = DsButtonEmphasis.secondary,
            size = DsButtonSize.small,
            density = density,
        )
        DsIconButton(
            icon = Lucide.Check,
            contentDescription = "Allow",
            onClick = {},
            size = DsButtonSize.small,
            density = density,
        )
        DsIconButton(icon = Lucide.Check, contentDescription = "Allow", onClick = {}, density = density)
        DsIconButton(
            icon = Lucide.ArrowLeft,
            contentDescription = "Back",
            onClick = {},
            emphasis = DsButtonEmphasis.quiet,
            size = DsButtonSize.small,
            density = density,
            tooltip = null,
        )
    }
}
