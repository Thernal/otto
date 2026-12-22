package io.thernal.otto.desktop.desk

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme

/** Over the chat while the owner reads up: how many lines came meanwhile; a press goes down to the newest. */
@Composable
internal fun DeskNewLinesKey(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DsButton(onClick = onClick, modifier = modifier, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
        DsIcon(icon = Lucide.ArrowDown, contentDescription = null, size = DsTheme.size.iconSm)
        DsText(text = if (count == 1) "1 new message" else "$count new messages")
    }
}
