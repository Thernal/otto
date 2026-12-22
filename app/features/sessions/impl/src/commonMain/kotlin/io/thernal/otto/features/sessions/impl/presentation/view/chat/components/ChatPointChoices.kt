package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_choices
import otto.features.sessions.impl.generated.resources.chat_escape
import otto.features.sessions.impl.generated.resources.chat_via_pick
import io.thernal.otto.core.designsystem.components.choices.DsChoice
import io.thernal.otto.core.designsystem.components.choices.DsChoices
import io.thernal.otto.core.designsystem.components.choices.DsChoicesCallbacks
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPoint
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPointChoice
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPointKind
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource

/** [point]: the one answered by picking; `null` while there is nothing to pick. */
internal data class ChatPointChoicesState(
    val point: ChatPoint?,
)

@Immutable
internal data class ChatPointChoicesCallbacks(
    val onOption: (String) -> Unit,
    val onEscape: () -> Unit,
)

/**
 * The point's answers over the composer, one per row with Otto's pick chosen beforehand; a press answers. A stuck
 * screen's have its question at their head, beside the key that sends it Esc. Typing is one more way to answer.
 */
@Composable
internal fun ChatPointChoices(
    state: State<ChatPointChoicesState>,
    callbacks: ChatPointChoicesCallbacks,
    modifier: Modifier = Modifier,
) {
    val point = state.value.point ?: return
    val question = point.title ?: stringResource(Res.string.chat_choices)

    DsChoices(
        question = question,
        choices = point.choices
            .map { choice -> DsChoice(text = choice.label, detail = choice.detail, isPick = choice.isPick) }
            .toImmutableList(),
        selected = point.choices.indexOfFirst { choice -> choice.isPick }.takeIf { index -> index >= 0 },
        pickLabel = stringResource(Res.string.chat_via_pick),
        callbacks = DsChoicesCallbacks(
            onSelect = { index -> point.choices.getOrNull(index)?.let { choice -> callbacks.onOption(choice.id) } },
            onEscape = callbacks.onEscape,
        ),
        modifier = modifier,
        escapeLabel = point.escapeKeys?.let { stringResource(Res.string.chat_escape) },
    )
}

@DsPreview
@Composable
private fun Preview() {
    ChatPointChoices(
        state = rememberUpdatedState(
            ChatPointChoicesState(
                point = ChatPoint(
                    key = "stuck",
                    kind = ChatPointKind.Screen,
                    title = "New MCP server: artoo",
                    choices = persistentListOf(
                        ChatPointChoice(id = "all", label = "Use all its servers"),
                        ChatPointChoice(id = "one", label = "Use this server", isPick = true),
                    ),
                    escapeKeys = "Escape",
                ),
            ),
        ),
        callbacks = ChatPointChoicesCallbacks(onOption = {}, onEscape = {}),
    )
}
