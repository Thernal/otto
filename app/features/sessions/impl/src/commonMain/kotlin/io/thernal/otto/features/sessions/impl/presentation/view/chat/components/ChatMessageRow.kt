package io.thernal.otto.features.sessions.impl.presentation.view.chat.components

import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.chat_claude
import otto.features.sessions.impl.generated.resources.chat_copy_code
import otto.features.sessions.impl.generated.resources.chat_direct
import otto.features.sessions.impl.generated.resources.chat_edit
import otto.features.sessions.impl.generated.resources.chat_read_aloud
import otto.features.sessions.impl.generated.resources.chat_retry
import otto.features.sessions.impl.generated.resources.chat_sending
import otto.features.sessions.impl.generated.resources.chat_sent
import otto.features.sessions.impl.generated.resources.chat_stop_reading
import otto.features.sessions.impl.generated.resources.chat_unsent
import otto.features.sessions.impl.generated.resources.chat_via_otto
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Hourglass
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquareTerminal
import com.composables.icons.lucide.TriangleAlert
import com.composables.icons.lucide.Volume
import com.composables.icons.lucide.Wrench
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.primary
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.markdown.DsCodeCopy
import io.thernal.otto.core.designsystem.components.markdown.DsMarkdown
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.domain.model.HistoryVia
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatDelivery
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatMessageItem
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatReading
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatRole
import org.jetbrains.compose.resources.stringResource

/**
 * [onResend] and [onEdit] take a message sent from the phone that did not go, [onRead] one of Claude's to read aloud,
 * by its id.
 */
@Immutable
internal data class ChatMessageRowCallbacks(
    val onResend: (String) -> Unit,
    val onEdit: (String) -> Unit,
    val onRead: (String) -> Unit,
    val onStopReading: () -> Unit,
)

@Composable
internal fun ChatMessageRow(
    state: State<ChatMessageItem>,
    callbacks: ChatMessageRowCallbacks,
    modifier: Modifier = Modifier,
) {
    val message = state.value

    when (message.role) {
        ChatRole.User -> UserMessage(
            message = message,
            onResend = callbacks.onResend,
            onEdit = callbacks.onEdit,
            modifier = modifier,
        )

        ChatRole.Assistant -> AssistantMessage(
            message = message,
            onRead = callbacks.onRead,
            onStopReading = callbacks.onStopReading,
            modifier = modifier,
        )

        ChatRole.Tool -> ToolMessage(message = message, modifier = modifier)

        ChatRole.Command -> CommandMessage(message = message, modifier = modifier)
    }
}

/** A message sent from the phone says where it is under its time; one that did not go offers to go again. */
@Composable
private fun UserMessage(
    message: ChatMessageItem,
    onResend: (String) -> Unit,
    onEdit: (String) -> Unit,
    modifier: Modifier,
) {
    val shape = DsTheme.rounding.radiusMd
    val space = DsTheme.space

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(space.space8),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = BubbleMaxWidth)
                .background(color = OtTheme.colors.overlay07, shape = shape)
                .padding(space.space12),
            verticalArrangement = Arrangement.spacedBy(space.space4),
        ) {
            SelectionContainer {
                DsText(text = message.text, style = DsTheme.typography.body, color = DsTheme.colors.content01)
            }
            Delivery(time = message.time, via = message.via, delivery = message.delivery)
        }
        if (message.delivery == ChatDelivery.Failed) {
            Unsent(onResend = { onResend(message.id) }, onEdit = { onEdit(message.id) })
        }
    }
}

@Composable
private fun Delivery(
    time: String,
    via: HistoryVia?,
    delivery: ChatDelivery?,
) {
    val icon = when (delivery) {
        ChatDelivery.Sending -> Lucide.Clock
        ChatDelivery.Sent -> Lucide.Check
        ChatDelivery.Failed, null -> null
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Time(
            time = when (via) {
                HistoryVia.Otto -> stringResource(Res.string.chat_via_otto, time)
                HistoryVia.Direct -> stringResource(Res.string.chat_direct, time)
                null -> time
            },
        )
        if (icon != null) {
            DsIcon(
                icon = icon,
                contentDescription = stringResource(
                    if (delivery == ChatDelivery.Sending) {
                        Res.string.chat_sending
                    } else {
                        Res.string.chat_sent
                    },
                ),
                size = DsTheme.size.iconSm,
                tint = DsTheme.colors.content03,
            )
        }
    }
}

@Composable
private fun Unsent(
    onResend: () -> Unit,
    onEdit: () -> Unit,
) {
    val danger = DsTheme.colors.danger

    Row(
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = Lucide.TriangleAlert, contentDescription = null, size = DsTheme.size.iconSm, tint = danger)
        DsText(text = stringResource(Res.string.chat_unsent), style = DsTheme.typography.caption, color = danger)
        DsButton(onClick = onEdit, emphasis = DsButtonEmphasis.quiet, size = DsButtonSize.small) {
            DsText(text = stringResource(Res.string.chat_edit))
        }
        DsButton(onClick = onResend, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
            DsText(text = stringResource(Res.string.chat_retry))
        }
    }
}

@Composable
private fun AssistantMessage(
    message: ChatMessageItem,
    onRead: (String) -> Unit,
    onStopReading: () -> Unit,
    modifier: Modifier,
) {
    val typography = DsTheme.typography
    val reading = message.reading

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(DsTheme.space.space4)) {
        DsText(
            text = stringResource(Res.string.chat_claude),
            style = typography.caption.copy(fontWeight = typography.weights.heavy),
            color = DsTheme.colors.content02,
        )
        DsMarkdown(
            text = message.text,
            style = typography.body,
            copy = DsCodeCopy(
                icon = Lucide.Copy,
                doneIcon = Lucide.Check,
                label = stringResource(Res.string.chat_copy_code),
            ),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Time(time = message.time)
            if (reading != null) {
                ReadAloud(reading = reading, onRead = { onRead(message.id) }, onStop = onStopReading)
            }
        }
    }
}

/** Has the Mac read the message aloud; while the Mac says it, and while it plays, it stops it. */
@Composable
private fun ReadAloud(
    reading: ChatReading,
    onRead: () -> Unit,
    onStop: () -> Unit,
) {
    val isIdle = reading == ChatReading.Idle

    DsIconButton(
        icon = when (reading) {
            ChatReading.Idle -> Lucide.Volume
            ChatReading.Fetching -> Lucide.Hourglass
            ChatReading.Playing -> Lucide.Square
        },
        contentDescription = stringResource(
            if (isIdle) {
                Res.string.chat_read_aloud
            } else {
                Res.string.chat_stop_reading
            },
        ),
        onClick = if (isIdle) {
            onRead
        } else {
            onStop
        },
        emphasis = if (reading == ChatReading.Playing) {
            DsButtonEmphasis.primary
        } else {
            DsButtonEmphasis.quiet
        },
        size = DsButtonSize.small,
    )
}

@Composable
private fun ToolMessage(
    message: ChatMessageItem,
    modifier: Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(
            icon = Lucide.Wrench,
            contentDescription = null,
            size = DsTheme.size.iconSm,
            tint = DsTheme.colors.content03,
        )
        SelectionContainer {
            DsText(
                text = message.text,
                style = DsTheme.typography.caption.copy(fontFamily = DsTheme.typography.fonts.mono),
                color = DsTheme.colors.content02,
                maxLines = TOOL_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** What a slash command printed, as the terminal showed it. */
@Composable
private fun CommandMessage(
    message: ChatMessageItem,
    modifier: Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.Top,
    ) {
        DsIcon(
            icon = Lucide.SquareTerminal,
            contentDescription = null,
            size = DsTheme.size.iconSm,
            tint = DsTheme.colors.content03,
        )
        SelectionContainer {
            DsText(
                text = message.text,
                style = DsTheme.typography.caption.copy(fontFamily = DsTheme.typography.fonts.mono),
                color = DsTheme.colors.content02,
                maxLines = COMMAND_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Time(time: String) {
    DsText(
        text = time,
        style = DsTheme.typography.caption,
        color = DsTheme.colors.content03,
    )
}

private val BubbleMaxWidth = DsTheme.space.space32 * 9

private const val TOOL_LINES = 2

/** A command's output shows whole up to a screenful. */
private const val COMMAND_LINES = 16

private val PreviewCallbacks = ChatMessageRowCallbacks(onResend = {}, onEdit = {}, onRead = {}, onStopReading = {})

@DsPreview
@Composable
private fun Preview() {
    Column(verticalArrangement = Arrangement.spacedBy(DsTheme.space.space12)) {
        ChatMessageRow(
            state = rememberUpdatedState(
                ChatMessageItem(id = "u1", role = ChatRole.User, text = "Run the protocol tests.", time = "11:42"),
            ),
            callbacks = PreviewCallbacks,
        )
        ChatMessageRow(
            state = rememberUpdatedState(
                ChatMessageItem(id = "a1:1", role = ChatRole.Tool, text = "Bash ./gradlew allTests", time = "11:43"),
            ),
            callbacks = PreviewCallbacks,
        )
        ChatMessageRow(
            state = rememberUpdatedState(
                ChatMessageItem(
                    id = "a2",
                    role = ChatRole.Assistant,
                    text = "All 18 passed.",
                    time = "11:44",
                    reading = ChatReading.Idle,
                ),
            ),
            callbacks = PreviewCallbacks,
        )
        ChatMessageRow(
            state = rememberUpdatedState(
                ChatMessageItem(
                    id = "o1",
                    role = ChatRole.User,
                    text = "Tag it.",
                    time = "11:45",
                    delivery = ChatDelivery.Sending,
                ),
            ),
            callbacks = PreviewCallbacks,
        )
        ChatMessageRow(
            state = rememberUpdatedState(
                ChatMessageItem(
                    id = "o2",
                    role = ChatRole.User,
                    text = "And push it.",
                    time = "11:45",
                    delivery = ChatDelivery.Failed,
                ),
            ),
            callbacks = PreviewCallbacks,
        )
    }
}
