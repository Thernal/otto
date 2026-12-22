package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_ask_choice
import otto.features.sessions.impl.generated.resources.chat_ask_next
import otto.features.sessions.impl.generated.resources.chat_ask_permission
import otto.features.sessions.impl.generated.resources.chat_ask_reply
import otto.features.sessions.impl.generated.resources.chat_ask_reply_note
import otto.features.sessions.impl.generated.resources.chat_ask_send
import otto.features.sessions.impl.generated.resources.chat_ask_step
import otto.features.sessions.impl.generated.resources.chat_close
import otto.features.sessions.impl.generated.resources.chat_phase_asks
import otto.features.sessions.impl.generated.resources.chat_phase_done
import otto.features.sessions.impl.generated.resources.chat_point_ended
import otto.features.sessions.impl.generated.resources.chat_point_failed
import otto.features.sessions.impl.generated.resources.chat_point_stuck
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.chip.DsChip
import io.thernal.otto.core.designsystem.components.say.DsSay
import io.thernal.otto.core.designsystem.components.say.DsSayCallbacks
import io.thernal.otto.core.designsystem.components.say.DsSayLanded
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPoint
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPointChoice
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPointKind
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.jetbrains.compose.resources.stringResource

/** [screen]: a stuck pane as it is now; [picked]: the labels taken of a question that takes several. */
internal data class ChatPointSayState(
    val point: ChatPoint,
    val isOpen: Boolean,
    val screen: String?,
    val picked: ImmutableSet<String>,
    val isAnswering: Boolean,
    val isEnded: Boolean,
)

@Immutable
internal data class ChatPointSayCallbacks(
    val onToggle: (String) -> Unit,
    val onOption: (String) -> Unit,
    val onPick: (String) -> Unit,
    val onNext: () -> Unit,
    val onClose: () -> Unit,
)

/**
 * Where the agent waits, or what it finished, said at the thread's end: a title with its glyph, and under it the words,
 * the command or the screen. A question that takes several is picked here; a failure and a finished agent have their
 * keys here too, while the session is there to take them.
 */
@Composable
internal fun ChatPointSay(
    state: ChatPointSayState,
    callbacks: ChatPointSayCallbacks,
    modifier: Modifier = Modifier,
) {
    val point = state.point
    val isOver = point.kind == ChatPointKind.Failure || point.kind == ChatPointKind.Done
    val hasClosingKeys = isOver && !state.isEnded
    val hasKeys = point.isMultiSelect || hasClosingKeys
    val text = if (point.kind == ChatPointKind.Screen) {
        state.screen ?: point.text
    } else {
        point.text
    }
    // A permission's title is the tool's name: it goes under the screen's own question.
    val tool = point.title?.takeIf { point.kind == ChatPointKind.Permission }
    val hasWords = !text.isNullOrBlank() || tool != null || point.count > 1

    DsSay(
        title = point.heading(isEnded = state.isEnded),
        isOpen = state.isOpen,
        callbacks = DsSayCallbacks(onToggle = { callbacks.onToggle(point.key) }),
        modifier = modifier,
        state = point.kind.toDsState(),
        landed = point.toLanded(),
        keys = if (hasKeys) {
            { Keys(state = state, callbacks = callbacks) }
        } else {
            null
        },
        description = if (hasWords) {
            { Words(point = point, tool = tool, text = text) }
        } else {
            null
        },
    )
}

@Composable
private fun ColumnScope.Words(
    point: ChatPoint,
    tool: String?,
    text: String?,
) {
    if (tool != null) {
        DsText(text = tool)
    }
    if (point.count > 1) {
        DsText(text = stringResource(Res.string.chat_ask_step, point.step + 1, point.count))
    }
    if (point.kind == ChatPointKind.Reply) {
        DsText(text = stringResource(Res.string.chat_ask_reply_note))
    }
    if (!text.isNullOrBlank()) {
        if (point.isCode) {
            ChatCode(text = text, isFollowed = point.kind == ChatPointKind.Screen)
        } else {
            DsText(text = text)
        }
    }
}

@Composable
private fun Keys(
    state: ChatPointSayState,
    callbacks: ChatPointSayCallbacks,
) {
    val point = state.point

    if (point.isMultiSelect) {
        point.choices.forEach { choice ->
            key(choice.id) {
                DsChip(isSelected = choice.label in state.picked, onClick = { callbacks.onPick(choice.label) }) {
                    DsText(text = choice.label)
                }
            }
        }
        val label = if (point.step == point.count - 1) {
            Res.string.chat_ask_send
        } else {
            Res.string.chat_ask_next
        }
        DsButton(
            onClick = callbacks.onNext,
            emphasis = DsButtonEmphasis.primary,
            size = DsButtonSize.small,
            enabled = state.picked.isNotEmpty() && !state.isAnswering,
        ) {
            DsText(text = stringResource(label))
        }
        return
    }
    // A failure offers what its computer offers; closing is always the app's own key, which asks first.
    val offered = if (point.kind == ChatPointKind.Failure) {
        point.choices.filterNot { choice -> choice.label == CLOSE_CHOICE }
    } else {
        emptyList()
    }
    DsButton(
        onClick = callbacks.onClose,
        emphasis = DsButtonEmphasis.secondary,
        size = DsButtonSize.small,
    ) {
        DsText(text = stringResource(Res.string.chat_close))
    }
    offered.forEach { choice ->
        key(choice.id) {
            DsButton(
                onClick = { callbacks.onOption(choice.id) },
                emphasis = DsButtonEmphasis.primary,
                size = DsButtonSize.small,
                enabled = !state.isAnswering,
            ) {
                DsText(text = choice.label)
            }
        }
    }
}

@Composable
private fun ChatPoint.heading(isEnded: Boolean): String {
    val at = time.orEmpty()
    return when (kind) {
        ChatPointKind.Question -> title ?: stringResource(Res.string.chat_phase_asks)

        ChatPointKind.Choice -> title ?: stringResource(Res.string.chat_ask_choice)

        ChatPointKind.Permission -> stringResource(Res.string.chat_ask_permission)

        ChatPointKind.Reply -> title ?: stringResource(Res.string.chat_ask_reply)

        ChatPointKind.Screen -> stringResource(Res.string.chat_point_stuck, at)

        ChatPointKind.Failure -> if (isEnded) {
            stringResource(Res.string.chat_point_ended, at)
        } else {
            stringResource(Res.string.chat_point_failed, at)
        }

        ChatPointKind.Done -> stringResource(Res.string.chat_phase_done)
    }
}

private fun ChatPointKind.toDsState(): DsState {
    return when (this) {
        ChatPointKind.Question,
        ChatPointKind.Choice,
        ChatPointKind.Permission,
        ChatPointKind.Reply,
        ChatPointKind.Screen,
        -> DsState.Needs

        ChatPointKind.Failure -> DsState.Failed

        ChatPointKind.Done -> DsState.Done
    }
}

private fun ChatPoint.toLanded(): DsSayLanded? {
    return when {
        !isLanded || kind == ChatPointKind.Done -> null
        kind == ChatPointKind.Failure -> DsSayLanded.Failed
        else -> DsSayLanded.Attention
    }
}

/** The word a daemon offers a failed agent's closing by. */
private const val CLOSE_CHOICE = "Close"

@DsPreview
@Composable
private fun Preview() {
    ChatPointSay(
        state = ChatPointSayState(
            point = ChatPoint(
                key = "failed",
                kind = ChatPointKind.Failure,
                text = "API Error: 529 overloaded_error",
                isCode = true,
                choices = persistentListOf(ChatPointChoice(id = "Start again", label = "Start again")),
                isLanded = true,
                time = "14:37",
            ),
            isOpen = true,
            screen = null,
            picked = persistentSetOf(),
            isAnswering = false,
            isEnded = false,
        ),
        callbacks = ChatPointSayCallbacks(onToggle = {}, onOption = {}, onPick = {}, onNext = {}, onClose = {}),
    )
}
