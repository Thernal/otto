package io.thernal.otto.core.designsystem.components.topbar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.state.DsStateGlyph
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.text.rememberChWidth
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/**
 * Whether the Mac is reachable, in a slot of reserved width: online it is the [onlineIcon] alone; offline, the
 * slashed glyph and how long ago it was seen ([age], four characters wide), all in ink, the colour of the thing to
 * read. [description] is what a screen reader says ("home-mac — offline for 14m; what you see is from then").
 */
@Composable
fun DsMacSlot(
    isOnline: Boolean,
    age: String,
    onlineIcon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors = DsTheme.colors
    val typography = DsTheme.typography
    val space = DsTheme.space
    val width = DsTheme.size.iconMd + space.space4 + rememberChWidth(
        style = typography.captionNum,
        count = DsTheme.frame.ageChars,
    )

    Row(
        modifier = modifier
            .clearAndSetSemantics { contentDescription = description }
            .width(width),
        horizontalArrangement = Arrangement.spacedBy(space = space.space4, alignment = Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isOnline) {
            DsIcon(icon = onlineIcon, contentDescription = null, size = DsTheme.size.iconMd, tint = colors.content02)
        } else {
            DsStateGlyph(state = DsState.Offline, contentDescription = null, size = DsTheme.frame.glyphSmall)
            DsText(
                text = age,
                style = typography.captionNum,
                color = colors.content01,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    Row(horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space16)) {
        DsMacSlot(isOnline = true, age = "", onlineIcon = Lucide.Monitor, description = "home-mac — online")
        DsMacSlot(isOnline = false, age = "14m", onlineIcon = Lucide.Monitor, description = "home-mac — offline")
    }
}
