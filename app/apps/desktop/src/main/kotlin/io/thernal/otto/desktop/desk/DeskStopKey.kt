package io.thernal.otto.desktop.desk

import androidx.compose.ui.input.key.Key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.composables.icons.lucide.CircleStop
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlinx.coroutines.launch

/** The Stop key of Otto's head: its icon and its word; busy while the daemon stops the turn, its tooltip the reason when off. */
@Composable
internal fun DeskStopKey(
    desk: DeskState,
    actions: DeskActions,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val emphasis = DsButtonEmphasis.quiet.copy(content = DsTheme.colors.content02)
    DeskTip(text = desk.otto.stopReason ?: "Stop Otto's turn  ${DeskChord(Key.Period).label()}", modifier = modifier) {
        DsButton(
            onClick = { scope.launch { actions.onStop() } },
            emphasis = emphasis,
            size = DsButtonSize.small,
            enabled = desk.otto.canStop || desk.isStopping,
            isBusy = desk.isStopping,
        ) {
            DsIcon(icon = Lucide.CircleStop, contentDescription = null, size = DsTheme.size.iconMd)
            DsText(text = "Stop", style = DsTheme.typography.label.copy(fontWeight = DsTheme.typography.weights.medium))
        }
    }
}
