package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.composables.icons.lucide.CircleSlash
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** In the composer's place while nothing can be written to the agent: [text] says why. */
@Composable
internal fun ChatFoot(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = DsTheme.size.targetMin)
            .padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space8),
        horizontalArrangement = Arrangement.spacedBy(
            space = DsTheme.space.space8,
            alignment = Alignment.CenterHorizontally,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(
            icon = icon,
            contentDescription = null,
            size = DsTheme.size.iconSm,
            tint = DsTheme.colors.content02,
        )
        DsText(
            text = text,
            style = DsTheme.typography.label,
            color = DsTheme.colors.content02,
        )
    }
}

@DsPreview
@Composable
private fun Preview() {
    ChatFoot(icon = Lucide.CircleSlash, text = "The session ended")
}
