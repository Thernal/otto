package io.thernal.otto.core.designsystem.components.agreement

import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Where an agreement between managers stands, in an outlined pill: the computer's mark, [value] (a computer's name, or
 * "The repo's own"; quiet while [isAgreed] is false — "Not agreed"), and a chevron. A press opens the choices, the
 * caller's menu anchored on it.
 */
@Composable
fun DsAgreementKey(
    value: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    density: DsDensity = DsDensity.Touch,
    isAgreed: Boolean = true,
) {
    val colors = DsTheme.colors
    val space = DsTheme.space
    val isDesk = density == DsDensity.Desk
    val tint = if (isAgreed) {
        colors.content01
    } else {
        colors.content02
    }

    Row(
        modifier = modifier
            .clip(DsTheme.rounding.radiusPill)
            .border(width = DsTheme.borderWidth.hairline, color = colors.border03, shape = DsTheme.rounding.radiusPill)
            .pressable(
                onPress = onClick,
                interactionSource = remember { MutableInteractionSource() },
                role = Role.DropdownList,
                label = description,
            )
            .defaultMinSize(
                minHeight = if (isDesk) {
                    DsTheme.frame.keyDesk
                } else {
                    DsTheme.size.targetMin
                },
            )
            .padding(
                start = if (isDesk) {
                    space.space12
                } else {
                    space.space16
                },
                end = if (isDesk) {
                    space.space10
                } else {
                    space.space12
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = Lucide.Monitor, contentDescription = null, size = DsTheme.size.iconSm, tint = tint)
        DsText(
            text = value,
            style = DsTheme.typography.label,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        DsIcon(
            icon = Lucide.ChevronDown,
            contentDescription = null,
            size = DsTheme.size.iconSm,
            tint = colors.content02,
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsAgreementKey(value = "Amber Otter", description = "Phone tests run on Amber Otter", onClick = {})
}
