package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_cancel
import otto.features.sessions.impl.generated.resources.chat_clear
import otto.features.sessions.impl.generated.resources.chat_clear_title
import otto.features.sessions.impl.generated.resources.chat_close
import otto.features.sessions.impl.generated.resources.chat_close_title
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.sheet.OverlayBottomSheet
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatConfirm
import org.jetbrains.compose.resources.stringResource

/**
 * [confirm]: what is asked about, `null` while nothing is. [childCount] agents it started stay running unless
 * [isClosingChildren]; closing them closes the [descendantCount] under it. [gitStatus] is the folder's state now.
 */
internal data class ChatConfirmSheetState(
    val confirm: ChatConfirm?,
    val name: String,
    val branch: String?,
    val isWorktree: Boolean,
    val childCount: Int,
    val descendantCount: Int,
    val isClosingChildren: Boolean,
    val gitStatus: String?,
)

@Immutable
internal data class ChatConfirmSheetCallbacks(
    val onChildren: (Boolean) -> Unit,
    val onConfirm: () -> Unit,
    val onDismiss: () -> Unit,
)

/** Asks before the agent is cleared or closed, and says what stays. */
@Composable
internal fun ChatConfirmSheet(
    state: State<ChatConfirmSheetState>,
    callbacks: ChatConfirmSheetCallbacks,
    modifier: Modifier = Modifier,
) {
    val sheet = state.value
    val isClear = sheet.confirm == ChatConfirm.Clear

    OverlayBottomSheet(
        isVisible = sheet.confirm != null,
        onDismissRequest = callbacks.onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space8),
            verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12),
        ) {
            DsText(
                text = stringResource(
                    if (isClear) {
                        Res.string.chat_clear_title
                    } else {
                        Res.string.chat_close_title
                    },
                    sheet.name,
                ),
                style = DsTheme.typography.title,
            )
            ChatConfirmText(state = sheet)
            if (!isClear && sheet.childCount > 0) {
                ChatConfirmChildren(state = sheet, onChildren = callbacks.onChildren)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(
                    space = DsTheme.space.space8,
                    alignment = Alignment.End,
                ),
            ) {
                DsButton(onClick = callbacks.onDismiss, emphasis = DsButtonEmphasis.quiet) {
                    DsText(text = stringResource(Res.string.chat_cancel))
                }
                DsButton(onClick = callbacks.onConfirm) {
                    DsText(
                        text = stringResource(
                            if (isClear) {
                                Res.string.chat_clear
                            } else {
                                Res.string.chat_close
                            },
                        ),
                    )
                }
            }
        }
    }
}

@DsPreview
@Composable
private fun Preview() {
    ChatConfirmSheet(
        state = rememberUpdatedState(
            ChatConfirmSheetState(
                confirm = ChatConfirm.Close,
                name = "Notification taps",
                branch = "feat/notify-landing",
                isWorktree = true,
                childCount = 2,
                descendantCount = 2,
                isClosingChildren = false,
                gitStatus = "feat/notify-landing · 2 changed · 3 ahead",
            ),
        ),
        callbacks = ChatConfirmSheetCallbacks(onChildren = {}, onConfirm = {}, onDismiss = {}),
    )
}
