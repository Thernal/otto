package io.thernal.otto.core.designsystem.components.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.dimension.withFontScale
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** The tag's drawing, shared by [DsProfileTag] and [DsProfileSwitch]: the icon and the word in the hue's container. */
@Composable
internal fun DsProfileChip(
    profile: DsProfile,
    label: String,
    modifier: Modifier = Modifier,
    isEdged: Boolean = false,
) {
    val hue = profile.hue()
    val shape = DsTheme.rounding.radiusXs
    val typography = DsTheme.typography
    val space = DsTheme.space
    val edge = if (isEdged) {
        Modifier.border(width = DsTheme.borderWidth.hairline, color = hue.accent, shape = shape)
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .height(DsTheme.frame.glyphSmall.withFontScale())
            .background(color = hue.container, shape = shape)
            .then(edge)
            .padding(PaddingValues(start = space.space6, end = space.space8)),
        horizontalArrangement = Arrangement.spacedBy(space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = profile.icon(), contentDescription = null, size = DsTheme.size.iconSm, tint = hue.onContainer)
        DsText(
            text = label,
            style = typography.caption.copy(fontWeight = typography.weights.medium),
            color = hue.onContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
