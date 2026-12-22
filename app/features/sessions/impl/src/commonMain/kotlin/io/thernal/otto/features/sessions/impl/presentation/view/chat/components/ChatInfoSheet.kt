package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_checkout
import otto.features.sessions.impl.generated.resources.chat_copy_branch
import otto.features.sessions.impl.generated.resources.chat_info_account
import otto.features.sessions.impl.generated.resources.chat_info_branch
import otto.features.sessions.impl.generated.resources.chat_info_children
import otto.features.sessions.impl.generated.resources.chat_info_context
import otto.features.sessions.impl.generated.resources.chat_info_model
import otto.features.sessions.impl.generated.resources.chat_info_move
import otto.features.sessions.impl.generated.resources.chat_info_parent
import otto.features.sessions.impl.generated.resources.chat_info_percent
import otto.features.sessions.impl.generated.resources.chat_info_repo
import otto.features.sessions.impl.generated.resources.chat_info_used
import otto.features.sessions.impl.generated.resources.chat_worktree
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Folder
import com.composables.icons.lucide.GitBranch
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.User
import com.composables.icons.lucide.Users
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.clipboard.rememberDsCopyText
import io.thernal.otto.core.designsystem.components.infosheet.DsInfoRow
import io.thernal.otto.core.designsystem.components.infosheet.DsInfoSheet
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAgent
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource

/** [agent]: whose info is shown; `null` while it is not. */
internal data class ChatInfoSheetState(
    val agent: ChatAgent?,
)

@Immutable
internal data class ChatInfoSheetCallbacks(
    val onParent: (String) -> Unit,
    val onMove: (String) -> Unit,
    val onDismiss: () -> Unit,
)

/**
 * Where the agent works and as whom. The agent that started it opens from its row; a press on another account moves the
 * work there, in a new chat.
 */
@Composable
internal fun ChatInfoSheet(
    state: State<ChatInfoSheetState>,
    callbacks: ChatInfoSheetCallbacks,
    modifier: Modifier = Modifier,
) {
    val agent = state.value.agent ?: return
    val copy = rememberDsCopyText()
    val branch = agent.branch

    DsInfoSheet(
        title = agent.name,
        rows = agent.toRows(onParent = callbacks.onParent, onMove = callbacks.onMove),
        onDismiss = callbacks.onDismiss,
        modifier = modifier,
        keys = if (branch == null) {
            null
        } else {
            {
                DsButton(
                    onClick = { copy(branch) },
                    emphasis = DsButtonEmphasis.secondary,
                    size = DsButtonSize.small,
                ) {
                    DsText(text = stringResource(Res.string.chat_copy_branch))
                }
            }
        },
    )
}

@Composable
private fun ChatAgent.toRows(
    onParent: (String) -> Unit,
    onMove: (String) -> Unit,
): ImmutableList<DsInfoRow> {
    val rows = mutableListOf(
        DsInfoRow(
            icon = Lucide.Folder,
            label = stringResource(Res.string.chat_info_repo),
            value = repo,
            detail = path,
            isDetailCode = true,
        ),
    )
    if (branch != null) {
        rows += DsInfoRow(
            icon = Lucide.GitBranch,
            label = stringResource(Res.string.chat_info_branch),
            value = branch,
            detail = stringResource(
                if (isWorktree) {
                    Res.string.chat_worktree
                } else {
                    Res.string.chat_checkout
                },
            ),
        )
    }
    if (model != null) {
        rows += DsInfoRow(icon = Lucide.Sparkles, label = stringResource(Res.string.chat_info_model), value = model)
    }
    rows += DsInfoRow(icon = Lucide.User, label = stringResource(Res.string.chat_info_account), value = account)
    otherAccounts.forEach { other ->
        rows += DsInfoRow(
            icon = Lucide.ArrowRight,
            label = stringResource(Res.string.chat_info_move),
            value = other.name,
            detail = other.used?.let { used -> stringResource(Res.string.chat_info_used, used) },
            onClick = { onMove(other.name) },
        )
    }
    if (parentId != null && parentName != null) {
        rows += DsInfoRow(
            icon = Lucide.Users,
            label = stringResource(Res.string.chat_info_parent),
            value = parentName,
            onClick = { onParent(parentId) },
        )
    } else if (childCount > 0) {
        rows += DsInfoRow(
            icon = Lucide.Users,
            label = stringResource(Res.string.chat_info_children),
            value = childCount.toString(),
        )
    }
    if (context != null) {
        rows += DsInfoRow(
            icon = Lucide.Cpu,
            label = stringResource(Res.string.chat_info_context),
            value = stringResource(Res.string.chat_info_percent, context),
        )
    }
    return rows.toImmutableList()
}
