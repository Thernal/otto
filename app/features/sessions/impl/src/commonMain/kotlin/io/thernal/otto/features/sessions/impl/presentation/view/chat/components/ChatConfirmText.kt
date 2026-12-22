package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_clear_branch
import otto.features.sessions.impl.generated.resources.chat_clear_folder
import otto.features.sessions.impl.generated.resources.chat_close_branch
import otto.features.sessions.impl.generated.resources.chat_close_folder
import otto.features.sessions.impl.generated.resources.chat_close_now
import otto.features.sessions.impl.generated.resources.chat_close_text
import otto.features.sessions.impl.generated.resources.chat_close_worktree
import otto.features.sessions.impl.generated.resources.chat_children_stay
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatConfirm
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What happens and what stays: the folder or worktree, the branch with its work, and for clearing its agents. */
@Composable
internal fun ChatConfirmText(
    state: ChatConfirmSheetState,
    modifier: Modifier = Modifier,
) {
    val branch = state.branch
    val lines = if (state.confirm == ChatConfirm.Clear) {
        listOfNotNull(
            if (branch == null) {
                stringResource(Res.string.chat_clear_folder)
            } else {
                stringResource(Res.string.chat_clear_branch, branch)
            },
            if (state.childCount > 0) {
                pluralStringResource(Res.plurals.chat_children_stay, state.childCount, state.childCount)
            } else {
                null
            },
        )
    } else {
        listOfNotNull(
            stringResource(Res.string.chat_close_text),
            when {
                branch == null -> stringResource(Res.string.chat_close_folder)
                state.isWorktree -> stringResource(Res.string.chat_close_worktree, branch)
                else -> stringResource(Res.string.chat_close_branch, branch)
            },
            state.gitStatus?.let { status -> stringResource(Res.string.chat_close_now, status) },
        )
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
    ) {
        lines.forEach { line ->
            DsText(text = line, style = DsTheme.typography.body, color = DsTheme.colors.content02)
        }
    }
}
