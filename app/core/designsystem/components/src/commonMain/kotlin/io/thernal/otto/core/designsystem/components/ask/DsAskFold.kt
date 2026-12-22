package io.thernal.otto.core.designsystem.components.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The "Show all" / "Show less" link at the foot of a desk card's body: on the card's colour, so it stands over the cut line. */
@Composable
internal fun DsAskFold(
    isOpen: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val label = if (isOpen) {
        "Show less"
    } else {
        "Show all"
    }
    val interactionSource = remember { MutableInteractionSource() }
    DsText(
        text = label,
        modifier = modifier
            .background(color = colors.background04, shape = DsTheme.rounding.radiusXs)
            .pressable(onPress = onToggle, interactionSource = interactionSource, role = Role.Button)
            .padding(horizontal = DsTheme.space.space6, vertical = DsTheme.space.space2),
        style = DsTheme.typography.caption.copy(fontWeight = DsTheme.typography.weights.medium),
        color = colors.content01,
        maxLines = 1,
    )
}
