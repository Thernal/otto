package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_manager_offline
import otto.features.otto.impl.generated.resources.otto_manager_waiting
import otto.features.otto.impl.generated.resources.otto_managers
import otto.features.otto.impl.generated.resources.otto_managers_close
import otto.features.otto.impl.generated.resources.otto_managers_find
import otto.features.otto.impl.generated.resources.otto_name
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.managerline.DsManagerLine
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.sheet.OverlayBottomSheet
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoManagerItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

internal data class OttoManagersSheetState(
    val isVisible: Boolean,
    val managers: ImmutableList<OttoManagerItem>,
)

@Immutable
internal data class OttoManagersSheetCallbacks(
    val onChoose: (String) -> Unit,
    val onClose: () -> Unit,
)

/**
 * Every computer's Otto, one row each: reachable or not, the computer and Otto's last word, an amber count while it
 * waits on the owner; the one the chat is with is marked, and a row chosen moves the chat to that manager. Past
 * [SEARCH_FROM] rows a field finds one by its computer or its words. A manager cannot be renamed yet: the protocol
 * carries no name for it.
 */
@Composable
internal fun OttoManagersSheet(
    state: State<OttoManagersSheetState>,
    callbacks: OttoManagersSheetCallbacks,
) {
    val sheet = state.value

    OverlayBottomSheet(
        isVisible = sheet.isVisible,
        onDismissRequest = callbacks.onClose,
    ) {
        if (sheet.isVisible) {
            Content(managers = sheet.managers, callbacks = callbacks)
        }
    }
}

@Composable
private fun Content(
    managers: ImmutableList<OttoManagerItem>,
    callbacks: OttoManagersSheetCallbacks,
) {
    val space = DsTheme.space
    var query by remember { mutableStateOf("") }
    val words = query.trim()
    val shown = if (words.isEmpty()) {
        managers
    } else {
        managers.filter { manager ->
            manager.computer.contains(other = words, ignoreCase = true) ||
                manager.lastLine.orEmpty().contains(other = words, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = DsTheme.size.sheetMax)
            .navigationBarsPadding()
            .padding(bottom = space.space12),
        verticalArrangement = Arrangement.spacedBy(space.space8),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = space.gutter, end = space.space4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DsText(
                text = stringResource(Res.string.otto_managers),
                modifier = Modifier.weight(1f).semantics { heading() },
                style = DsTheme.typography.heading,
            )
            DsIconButton(
                icon = Lucide.X,
                contentDescription = stringResource(Res.string.otto_managers_close),
                onClick = callbacks.onClose,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
            )
        }
        if (managers.size > SEARCH_FROM) {
            DsTextField(
                text = rememberUpdatedState(query),
                onChange = { text -> query = text },
                modifier = Modifier.fillMaxWidth().padding(horizontal = space.gutter),
                placeholder = stringResource(Res.string.otto_managers_find),
            )
        }
        Column(
            modifier = Modifier
                .weight(weight = 1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = space.space8),
        ) {
            shown.forEach { manager ->
                DsManagerLine(
                    name = stringResource(Res.string.otto_name),
                    detail = manager.detail(),
                    isReachable = manager.isOnline,
                    onPress = { callbacks.onChoose(manager.macId) },
                    waiting = manager.waiting,
                    waitingDescription = stringResource(Res.string.otto_manager_waiting, manager.waiting),
                    isCurrent = manager.isCurrent,
                )
            }
        }
    }
}

/** The computer, then since when it is offline, or else Otto's last word there. */
@Composable
private fun OttoManagerItem.detail(): String {
    val said = offlineSince?.let { since -> stringResource(Res.string.otto_manager_offline, since) } ?: lastLine
    return listOfNotNull(computer, said).joinToString(SEPARATOR)
}

/** Past this many managers the sheet leads with a field that finds one. */
private const val SEARCH_FROM = 8

private const val SEPARATOR = " · "

@DsPreview
@Composable
private fun Preview() {
    Content(
        managers = persistentListOf(
            preview(
                macId = "heron",
                computer = "Quiet Heron",
                line = "Which Atlas agent?",
                waiting = 1,
                isCurrent = true,
            ),
            preview(macId = "otter", computer = "Amber Otter", line = "Asks: send build 88?", waiting = 1),
            preview(macId = "lynx", computer = "Slate Lynx", line = "Figma fidelity: phase 2 pushed"),
            preview(macId = "finch", computer = "Copper Finch", offlineSince = "11:20"),
        ),
        callbacks = OttoManagersSheetCallbacks(onChoose = {}, onClose = {}),
    )
}

private fun preview(
    macId: String,
    computer: String,
    line: String? = null,
    offlineSince: String? = null,
    waiting: Int = 0,
    isCurrent: Boolean = false,
): OttoManagerItem {
    return OttoManagerItem(
        macId = macId,
        computer = computer,
        lastLine = line,
        offlineSince = offlineSince,
        waiting = waiting,
        isCurrent = isCurrent,
    )
}
