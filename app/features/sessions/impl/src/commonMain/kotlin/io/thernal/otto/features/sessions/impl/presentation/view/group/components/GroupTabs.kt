package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import com.composables.icons.lucide.Bot
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import io.thernal.otto.core.designsystem.components.ot.OtMenu
import io.thernal.otto.core.designsystem.components.ot.OtMenuItem
import io.thernal.otto.core.designsystem.components.ot.OtNameDialog
import io.thernal.otto.core.designsystem.components.ot.OtNameWords
import io.thernal.otto.core.designsystem.components.ot.OtTab
import io.thernal.otto.core.designsystem.components.ot.OtTabs
import io.thernal.otto.core.designsystem.components.ot.otBottomRule
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.features.sessions.impl.presentation.view.group.model.GroupTab
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_new_agent
import otto.features.sessions.impl.generated.resources.group_rename
import otto.features.sessions.impl.generated.resources.group_rename_cancel
import otto.features.sessions.impl.generated.resources.group_rename_own
import otto.features.sessions.impl.generated.resources.group_rename_save

/** The project's agents: a tap shows one, a long press opens its menu. */
@Composable
internal fun GroupTabs(
    tabs: ImmutableList<GroupTab>,
    selected: String?,
    onSelect: (sessionId: String) -> Unit,
    onRename: (sessionId: String, name: String) -> Unit,
    onNewAgent: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var held by remember { mutableStateOf<GroupTab?>(null) }
    var renamed by remember { mutableStateOf<GroupTab?>(null) }

    held?.let { tab ->
        OtMenu(at = IntOffset.Zero, onDismiss = { held = null }, whose = tab.title) {
            OtMenuItem(
                label = stringResource(Res.string.group_rename),
                onClick = {
                    held = null
                    renamed = tab
                },
                icon = Lucide.Pencil,
            )
            OtMenuItem(
                label = stringResource(Res.string.group_new_agent),
                onClick = {
                    held = null
                    onNewAgent()
                },
                icon = Lucide.Bot,
            )
        }
    }
    renamed?.let { tab ->
        OtNameDialog(
            name = tab.title,
            words = OtNameWords(
                title = stringResource(Res.string.group_rename),
                placeholder = stringResource(Res.string.group_rename_own),
                save = stringResource(Res.string.group_rename_save),
                cancel = stringResource(Res.string.group_rename_cancel),
            ),
            onSave = { name -> onRename(tab.sessionId, name) },
            onDismiss = { renamed = null },
        )
    }
    OtTabs(
        tabs = tabs.map { tab -> OtTab(key = tab.sessionId, title = tab.title, state = tab.state) },
        selected = selected,
        onSelect = onSelect,
        onMenu = { sessionId, _ -> held = tabs.firstOrNull { tab -> tab.sessionId == sessionId } },
        modifier = modifier.fillMaxWidth().otBottomRule(OtTheme.colors.border01),
    )
}
