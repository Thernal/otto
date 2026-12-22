package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_subagents_close
import otto.features.sessions.impl.generated.resources.chat_subagents_started_by
import otto.features.sessions.impl.generated.resources.chat_subagents_title
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.subagents.DsSubagentRow
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.core.designsystem.overlay.api.presentation.sheet.OverlayBottomSheet
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toDsState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toTag
import io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper.toWord
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatSubagent
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource

/** The agents [parentName] started, the ones that wait first; [isVisible] while the owner keeps the sheet open. */
@Immutable
internal data class ChatSubagentsSheetState(
    val isVisible: Boolean,
    val parentName: String,
    val subagents: ImmutableList<ChatSubagent>,
)

@Immutable
internal data class ChatSubagentsSheetCallbacks(
    val onOpen: (String) -> Unit,
    val onDismiss: () -> Unit,
)

/** The agents the open one started; a row opens that agent's chat on top of this one. */
@Composable
internal fun ChatSubagentsSheet(
    state: State<ChatSubagentsSheetState>,
    callbacks: ChatSubagentsSheetCallbacks,
    modifier: Modifier = Modifier,
) {
    val sheet = state.value

    OverlayBottomSheet(
        isVisible = sheet.isVisible,
        onDismissRequest = callbacks.onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = DsTheme.space.gutter)
                .padding(bottom = DsTheme.space.space8),
            verticalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    DsText(
                        text = stringResource(Res.string.chat_subagents_title),
                        modifier = Modifier.semantics { heading() },
                        style = DsTheme.typography.heading,
                    )
                    DsText(
                        text = stringResource(Res.string.chat_subagents_started_by, sheet.parentName),
                        style = DsTheme.typography.caption,
                        color = DsTheme.colors.content02,
                        maxLines = 1,
                    )
                }
                DsIconButton(
                    icon = Lucide.X,
                    contentDescription = stringResource(Res.string.chat_subagents_close),
                    onClick = callbacks.onDismiss,
                    emphasis = DsButtonEmphasis.quiet,
                    size = DsButtonSize.small,
                )
            }
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                sheet.subagents.forEach { subagent ->
                    ChatSubagentRow(subagent = subagent, onOpen = { callbacks.onOpen(subagent.id) })
                }
            }
        }
    }
}

@Composable
private fun ChatSubagentRow(
    subagent: ChatSubagent,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = subagent.state.toDsState(isEnded = false)
    val word = stringResource(subagent.state.toWord())

    DsSubagentRow(
        name = subagent.name,
        line = subagent.line?.takeIf { line -> line.isNotBlank() } ?: word,
        state = state,
        stateDescription = word,
        onOpen = onOpen,
        modifier = modifier,
        tag = subagent.state.toTag()?.let { tag -> stringResource(tag) },
        tagState = state.takeIf { it == DsState.Needs || it == DsState.Failed },
    )
}

@DsPreview
@Composable
private fun Preview() {
    ChatSubagentsSheet(
        state = rememberUpdatedState(
            ChatSubagentsSheetState(
                isVisible = true,
                parentName = "Release",
                subagents = persistentListOf(
                    ChatSubagent(
                        id = "s1",
                        name = "Tablet layout",
                        state = SessionState.Asks,
                        line = "Should the rail stay on a tablet in portrait?",
                    ),
                    ChatSubagent(id = "s2", name = "Deep link routes", state = SessionState.Working, line = null),
                    ChatSubagent(id = "s3", name = "Release notes", state = SessionState.Done, line = "Done"),
                ),
            ),
        ),
        callbacks = ChatSubagentsSheetCallbacks(onOpen = {}, onDismiss = {}),
    )
}
