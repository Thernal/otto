package io.thernal.otto.features.otto.impl.presentation.view.otto.components

import otto.features.otto.impl.generated.resources.Res
import otto.features.otto.impl.generated.resources.otto_copy_code
import otto.features.otto.impl.generated.resources.otto_event_fold
import otto.features.otto.impl.generated.resources.otto_event_unfold
import otto.features.otto.impl.generated.resources.otto_no
import otto.features.otto.impl.generated.resources.otto_quote_open
import otto.features.otto.impl.generated.resources.otto_reply
import otto.features.otto.impl.generated.resources.otto_report_asks
import otto.features.otto.impl.generated.resources.otto_report_checked
import otto.features.otto.impl.generated.resources.otto_report_state
import otto.features.otto.impl.generated.resources.otto_retry
import otto.features.otto.impl.generated.resources.otto_sending
import otto.features.otto.impl.generated.resources.otto_unsent
import otto.features.otto.impl.generated.resources.otto_worker_name
import otto.features.otto.impl.generated.resources.otto_yes
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Clock
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.TriangleAlert
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.emphasis.secondary
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.icon.DsIcon
import io.thernal.otto.core.designsystem.components.markdown.DsCodeCopy
import io.thernal.otto.core.designsystem.components.markdown.DsMarkdown
import io.thernal.otto.core.designsystem.components.modifier.pressable
import io.thernal.otto.core.designsystem.components.ot.OtAction
import io.thernal.otto.core.designsystem.components.ot.OtActions
import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.quote.DsQuote
import io.thernal.otto.core.designsystem.components.selection.DsReplySelection
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.otto.impl.presentation.view.otto.action.model.OttoActionItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFilePhase
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageDelivery
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoReportItem
import org.jetbrains.compose.resources.stringResource

/**
 * The owner's words on the right on a quiet ground, Otto's in markdown on the left on the page itself, a worker's report or
 * last message on the left under the worker's name, the daemon's events small and dim between. The words of each are selectable.
 * A message with a say is its title, link and keys instead ([OttoSayMessage]).
 * Otto's newest yes-or-no question carries its two answers; [onReply] takes the
 * message's id and the answer. A message with a file is its card; [OttoThreadCallbacks.onFile] takes the file tapped.
 */
@Composable
internal fun OttoMessageRow(
    state: State<OttoMessageItem>,
    card: State<OttoActionItem?>,
    filePhase: State<OttoFilePhase>,
    callbacks: OttoThreadCallbacks,
    isHighlighted: Boolean,
    isSayKeySent: Boolean,
    modifier: Modifier = Modifier,
) {
    val message = state.value
    val action = card.value
    val isAnswerable = message.delivery == null && !(message.kind == OttoMessageKind.Event && action != null)
    val onReply = { selected: String? -> callbacks.onStartReply(message.id, selected) }
    // A card and a file are their own message, whatever words came with them.
    val say = message.say?.takeIf {
        message.file == null && !(message.kind == OttoMessageKind.Event && action != null)
    }
    val row = @Composable {
        if (say != null) {
            OttoSayMessage(
                state = OttoSayMessageState(id = message.id, say = say, isKeySent = isSayKeySent),
                callbacks = OttoSayMessageCallbacks(
                    onKey = { key -> callbacks.onSayKey(message.id, key) },
                    onLink = callbacks.onSayLink,
                    onReply = onReply,
                ),
            )
        } else {
            when (message.kind) {
                OttoMessageKind.Owner -> OwnerMessage(
                    message = message,
                    onResend = { callbacks.onResend(message.id) },
                    onReply = onReply,
                    onQuote = callbacks.onOpenQuote,
                )

                OttoMessageKind.Otto -> if (message.file != null) {
                    OttoFileMessage(
                        message = message,
                        file = message.file,
                        phase = filePhase,
                        onOpen = callbacks.onFile,
                    )
                } else {
                    OttoMessage(
                        message = message,
                        onAnswer = { text -> callbacks.onReply(message.id, text) },
                        onReply = onReply,
                    )
                }

                OttoMessageKind.Worker -> WorkerMessage(
                    text = message.report?.let { report -> reportText(report = report) } ?: message.text,
                    onReply = onReply,
                )

                OttoMessageKind.Event -> if (action != null) {
                    OttoActionCard(
                        card = action,
                        onRun = callbacks.onAction,
                    )
                } else {
                    EventMessage(message = message, onReply = onReply)
                }
            }
        }
    }

    if (isAnswerable) {
        OttoReplyable(
            text = message.text,
            isHighlighted = isHighlighted,
            onReply = { onReply(null) },
            modifier = modifier,
            content = row,
        )
    } else {
        Box(modifier = modifier) { row() }
    }
}

/** A worker's report in markdown: its state, what it asks, what changed and how it was checked. */
@Composable
private fun reportText(report: OttoReportItem): String {
    return listOfNotNull(
        "**" + stringResource(Res.string.otto_report_state, report.state) + "**",
        report.question?.let { asked -> "**" + stringResource(Res.string.otto_report_asks, asked) + "**" },
        report.changed.takeIf { lines -> lines.isNotEmpty() }?.joinToString(separator = "\n") { line -> "- $line" },
        report.verified?.let { checked -> "*" + stringResource(Res.string.otto_report_checked, checked) + "*" },
    ).joinToString(separator = "\n\n")
}

/** At the right on a quiet ground, at most four fifths of the width; [OttoMessageItem.source] under what came from elsewhere. */
@Composable
private fun OwnerMessage(
    message: OttoMessageItem,
    onResend: () -> Unit,
    onReply: (String?) -> Unit,
    onQuote: (String) -> Unit,
) {
    val colors = OtTheme.colors
    val shape = RoundedCornerShape(OtTheme.metrics.radiusMd)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Column(
            modifier = Modifier.widthIn(max = maxWidth * OWNER_SHARE),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(OtSpace.s4),
        ) {
            DsReplySelection(
                replyLabel = stringResource(Res.string.otto_reply),
                onReply = { selected -> onReply(selected) },
            ) {
                Column(
                    modifier = Modifier
                        .clip(shape)
                        .background(color = colors.overlay07, shape = shape)
                        .padding(horizontal = OtSpace.s12, vertical = OtSpace.s6),
                    verticalArrangement = Arrangement.spacedBy(OtSpace.s6),
                ) {
                    message.reply?.let { quote ->
                        DsQuote(
                            caption = quote.caption(isReplying = false),
                            text = quote.text,
                            maxLines = QUOTE_LINES,
                            isInBubble = true,
                            onClick = { onQuote(quote.messageId) },
                            onClickLabel = stringResource(Res.string.otto_quote_open),
                        )
                    }
                    DsText(text = message.text, style = OtTheme.type.read, color = colors.content01)
                }
            }
            message.source?.let { source ->
                DsText(text = source, style = OtTheme.type.small, color = colors.content05)
            }
            if (message.delivery == OttoMessageDelivery.Sending) {
                DsIcon(
                    icon = Lucide.Clock,
                    contentDescription = stringResource(Res.string.otto_sending),
                    size = OtTheme.metrics.iconSm,
                    tint = colors.content05,
                )
            }
            if (message.delivery == OttoMessageDelivery.Failed) {
                Unsent(onResend = onResend)
            }
        }
    }
}

@Composable
private fun Unsent(onResend: () -> Unit) {
    val danger = DsTheme.colors.danger

    Row(
        horizontalArrangement = Arrangement.spacedBy(DsTheme.space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(icon = Lucide.TriangleAlert, contentDescription = null, size = DsTheme.size.iconSm, tint = danger)
        DsText(text = stringResource(Res.string.otto_unsent), style = DsTheme.typography.caption, color = danger)
        DsButton(onClick = onResend, emphasis = DsButtonEmphasis.secondary, size = DsButtonSize.small) {
            DsText(text = stringResource(Res.string.otto_retry))
        }
    }
}

/** Plain words at the left, no ground under them; a yes-or-no question's two answers below. */
@Composable
private fun OttoMessage(
    message: OttoMessageItem,
    onAnswer: (String) -> Unit,
    onReply: (String?) -> Unit,
) {
    val no = stringResource(Res.string.otto_no)
    val yes = stringResource(Res.string.otto_yes)

    Column(verticalArrangement = Arrangement.spacedBy(OtSpace.s8)) {
        Words(text = message.text, onReply = onReply)
        if (message.isYesNo) {
            OtActions(
                actions = listOf(
                    OtAction(label = no, emphasis = OtEmphasis.Secondary, onClick = { onAnswer(no) }),
                    OtAction(label = yes, emphasis = OtEmphasis.Primary, onClick = { onAnswer(yes) }),
                ),
                modifier = Modifier.padding(horizontal = OtSpace.s10),
            )
        }
    }
}

/** A worker's words under whose they are. */
@Composable
private fun WorkerMessage(
    text: String,
    onReply: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(OtSpace.s2)) {
        DsText(
            text = stringResource(Res.string.otto_worker_name),
            modifier = Modifier.padding(horizontal = OtSpace.s10),
            style = OtTheme.type.small,
            color = OtTheme.colors.content05,
        )
        Words(text = text, onReply = onReply)
    }
}

/** Markdown in a chat's size; a part of it selected can be answered, its code copied. */
@Composable
private fun Words(
    text: String,
    onReply: (String?) -> Unit,
) {
    val copy = DsCodeCopy(
        icon = Lucide.Copy,
        doneIcon = Lucide.Check,
        label = stringResource(Res.string.otto_copy_code),
    )

    DsReplySelection(replyLabel = stringResource(Res.string.otto_reply), onReply = { selected -> onReply(selected) }) {
        DsMarkdown(
            text = text.trimEnd(),
            modifier = Modifier.fillMaxWidth().padding(horizontal = OtSpace.s10),
            style = OtTheme.type.read,
            color = OtTheme.colors.content02,
            copy = copy,
            isInBubble = true,
        )
    }
}

/** A daemon's event, dim and short; one cut at [EVENT_LINES] lines shows whole on a tap, and folds on the next. */
@Composable
private fun EventMessage(
    message: OttoMessageItem,
    onReply: (String?) -> Unit,
) {
    var isOpen by remember(message.id) { mutableStateOf(false) }
    var isCut by remember(message.id) { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pressable(
                onPress = { isOpen = !isOpen },
                interactionSource = interactionSource,
                enabled = isCut || isOpen,
                label = stringResource(
                    if (isOpen) {
                        Res.string.otto_event_fold
                    } else {
                        Res.string.otto_event_unfold
                    },
                ),
            ),
        verticalArrangement = Arrangement.spacedBy(DsTheme.space.space2),
    ) {
        DsReplySelection(
            replyLabel = stringResource(Res.string.otto_reply),
            onReply = { selected -> onReply(selected) },
        ) {
            DsText(
                text = message.text,
                modifier = Modifier.padding(horizontal = OtSpace.s10),
                style = OtTheme.type.small,
                color = OtTheme.colors.content05,
                maxLines = if (isOpen) {
                    Int.MAX_VALUE
                } else {
                    EVENT_LINES
                },
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout -> isCut = isCut || layout.hasVisualOverflow },
            )
        }
    }
}

private const val EVENT_LINES = 4
private const val QUOTE_LINES = 3
private const val OWNER_SHARE = 0.8f
