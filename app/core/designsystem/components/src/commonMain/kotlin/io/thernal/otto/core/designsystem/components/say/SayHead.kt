package io.thernal.otto.core.designsystem.components.say

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.tree.DsTreeChevron
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The title's line, which unfolds the description when there is one. */
@Composable
internal fun SayHead(
    title: String,
    isOpen: Boolean,
    isFoldable: Boolean,
    onToggle: () -> Unit,
    icon: ImageVector,
    state: DsState?,
    stateDescription: String?,
    density: DsDensity,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val interactionSource = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .then(
                if (isFoldable) {
                    Modifier
                        .clip(DsTheme.rounding.radiusXs)
                        .pressable(onPress = onToggle, interactionSource = interactionSource)
                } else {
                    Modifier
                },
            )
            .defaultMinSize(
                minHeight = when (density) {
                    DsDensity.Touch -> DsTheme.size.targetMin
                    DsDensity.Desk -> DsTheme.frame.keyDesk
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space10),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (state != null) {
            DsStateGlyph(state = state, contentDescription = stateDescription, size = DsTheme.frame.glyphSmall)
        } else {
            DsIcon(icon = icon, contentDescription = null, size = DsTheme.frame.glyphSmall, tint = colors.content02)
        }
        DsText(
            text = title,
            modifier = Modifier.weight(weight = 1f, fill = false),
            style = typography.label.copy(fontWeight = typography.weights.medium),
        )
        if (isFoldable) {
            DsTreeChevron(isOpen = isOpen)
        }
    }
}
