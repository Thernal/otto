package io.thernal.otto.core.designsystem.components.readonlyfoot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.Lock
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** In the composer's place of a chat that cannot be written to: [text] says why, [actionLabel] what can still be done. */
@Composable
fun DsReadOnlyFoot(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = DsTheme.size.targetMin)
            .padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space8),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(
            icon = Lucide.Lock,
            contentDescription = null,
            size = DsTheme.size.iconSm,
            tint = DsTheme.colors.content02,
        )
        DsText(
            text = text,
            modifier = Modifier.weight(1f),
            style = DsTheme.typography.label,
            color = DsTheme.colors.content02,
        )
        DsButton(onClick = onAction, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
            DsText(text = actionLabel)
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    DsReadOnlyFoot(text = "Read-only", actionLabel = "Reopen", onAction = {})
}
