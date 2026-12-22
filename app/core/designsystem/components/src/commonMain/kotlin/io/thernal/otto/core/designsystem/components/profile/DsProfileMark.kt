package io.thernal.otto.core.designsystem.components.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.tooltip.DsTooltip
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * The profile's icon alone, in a tile tinted by the profile's hue: a sign of a closed set of two, so it may stand
 * without its word. [description] is what a screen reader says ("Work profile"); with [tooltip] a long press or a
 * resting mouse names it ("Work").
 */
@Composable
fun DsProfileMark(
    profile: DsProfile,
    description: String,
    modifier: Modifier = Modifier,
    tooltip: String? = null,
) {
    if (tooltip == null) {
        Tile(profile = profile, description = description, modifier = modifier)
    } else {
        DsTooltip(text = tooltip, modifier = modifier) {
            Tile(profile = profile, description = description)
        }
    }
}

@Composable
private fun Tile(
    profile: DsProfile,
    description: String,
    modifier: Modifier = Modifier,
) {
    val hue = profile.hue()
    Box(
        modifier = modifier
            .clearAndSetSemantics {
                role = Role.Image
                contentDescription = description
            }
            .size(DsTheme.size.iconSm + DsTheme.space.space8)
            .background(color = hue.container, shape = DsTheme.rounding.radiusXs),
        contentAlignment = Alignment.Center,
    ) {
        DsIcon(icon = profile.icon(), contentDescription = null, size = DsTheme.size.iconSm, tint = hue.onContainer)
    }
}

@DsPreview
@Composable
private fun Preview() {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8)) {
        DsProfileMark(profile = DsProfile.Personal, description = "Personal profile")
        DsProfileMark(profile = DsProfile.Work, description = "Work profile", tooltip = "Work")
    }
}
