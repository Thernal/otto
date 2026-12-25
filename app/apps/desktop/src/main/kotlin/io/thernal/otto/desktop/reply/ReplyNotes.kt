package io.thernal.otto.desktop.reply

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.OtTooltip
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.desktop.home.HomeChords
import io.thernal.otto.desktop.home.after

/** What a comment's keys do. */
internal class NoteActions(
    val onSendOne: (Int) -> Unit,
    val onSendAll: () -> Unit,
)

/** The comment on [line] being written, in a frame as the terminal's own prompt has. */
@Composable
internal fun LineNote(reply: Reply, line: Int, actions: NoteActions, style: TextStyle, cell: Dp) {
    val colors = OtTheme.colors
    val text = reply.comments[line].orEmpty()
    val isKept = remember(line) { text.isNotBlank() }
    val words = style.copy(color = colors.content01)
    Box(Modifier.widthIn(max = cell * FRAME_CELLS).fillMaxWidth().background(colors.background02)) {
        Row(
            Modifier
                .padding(bottom = OtTheme.metrics.targetMin / 2)
                .fillMaxWidth()
                .border(1.dp, colors.content02, RoundedCornerShape(OtTheme.metrics.radiusXs))
                .padding(horizontal = cell, vertical = OtSpace.s10),
        ) {
            BasicText("❯ ", style = words)
            NoteField(
                text = text,
                label = "Comment on: ${reply.lines[line].raw}",
                onType = { reply.type(line, it) },
                onEnter = { isCommand -> if (isCommand) actions.onSendOne(line) else reply.leave() },
                onEscape = reply::leave,
                style = words,
                modifier = Modifier.weight(1f),
            )
        }
        EdgeKeys(cell) {
            TextKey("send now", HomeChords.Done.after("Send this one alone, now"), { actions.onSendOne(line) }, style, cell)
            TextKey(if (isKept) "keep" else "add", "Keep it, to send with the others  ↵", reply::leave, style, cell)
            if (isKept) TextKey("delete", "Delete this comment", { reply.remove(line) }, style, cell)
        }
    }
}

/**
 * The prompt over the agent's own: how many comments wait, and the owner's words to go before them. Its count opens
 * the list of them, for those whose lines are off the screen.
 */
@Composable
internal fun DraftsPrompt(reply: Reply, actions: NoteActions, style: TextStyle, cell: Dp) {
    val colors = OtTheme.colors
    val count = reply.drafts.size
    val comments = if (count == 1) "1 comment" else "$count comments"
    var isListed by remember { mutableStateOf(false) }
    val rule = if (reply.isPromptFocused) colors.content02 else colors.content06
    val words = style.copy(color = colors.content01)
    DisposableEffect(reply) { onDispose { reply.isPromptFocused = false } }
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.background02)
            .drawBehind { drawLine(rule, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .padding(vertical = OtSpace.s6),
    ) {
        if (isListed) {
            Column(Modifier.heightIn(max = LIST_MOST).verticalScroll(rememberScrollState())) {
                reply.drafts.forEach { line -> DraftRow(reply, line, actions, style, cell) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("❯", style = words, modifier = Modifier.padding(start = cell))
            TextKey("[$comments]", if (isListed) "Hide them" else "Show them", { isListed = !isListed }, style, cell, isStrong = true)
            Box(Modifier.weight(1f)) {
                if (reply.words.isEmpty()) BasicText("Add a message, or just send", style = style.copy(color = colors.content05))
                NoteField(
                    text = reply.words,
                    label = "Words to send with the $comments",
                    onType = { reply.words = it },
                    onEnter = { actions.onSendAll() },
                    onEscape = { reply.isPromptFocused = false },
                    style = words,
                    isTakingFocus = false,
                    modifier = Modifier.fillMaxWidth().onFocusChanged {
                        reply.isPromptFocused = it.isFocused
                        if (it.isFocused) reply.leave()
                    },
                )
            }
            val label = if (count == 1) "send" else "send all"
            TextKey(label, HomeChords.SendComments.after("One message: your words, then each line with its comment"), actions.onSendAll, style, cell, isStrong = true)
        }
    }
}

@Composable
private fun DraftRow(reply: Reply, line: Int, actions: NoteActions, style: TextStyle, cell: Dp) {
    val colors = OtTheme.colors
    Row(Modifier.fillMaxWidth().padding(start = cell * 3), verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            "> " + reply.lines[line].raw,
            style = style.copy(color = colors.content05),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        BasicText(
            reply.comments[line].orEmpty().trim().replace('\n', ' '),
            style = style.copy(color = colors.content01),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = cell),
        )
        TextKey("send now", "Send this one alone, now", { actions.onSendOne(line) }, style, cell)
        TextKey("edit", "Edit this comment", { reply.write(line) }, style, cell)
        TextKey("delete", "Delete this comment", { reply.remove(line) }, style, cell)
    }
}

/** A text being written: Enter is [onEnter], with the command key held or not; Shift and Enter start a new line. */
@Composable
private fun NoteField(
    text: String,
    label: String,
    onType: (String) -> Unit,
    onEnter: (isCommand: Boolean) -> Unit,
    onEscape: () -> Unit,
    style: TextStyle,
    modifier: Modifier = Modifier,
    isTakingFocus: Boolean = true,
) {
    var value by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    // Sent and emptied from outside.
    LaunchedEffect(text) { if (text != value.text) value = TextFieldValue(text, TextRange(text.length)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (isTakingFocus) focus.requestFocus() }
    val take = { next: TextFieldValue ->
        value = next
        onType(next.text)
    }
    BasicTextField(
        value = value,
        onValueChange = take,
        textStyle = style,
        cursorBrush = SolidColor(style.color),
        modifier = modifier
            .heightIn(max = FIELD_MOST)
            .verticalScroll(rememberScrollState())
            .focusRequester(focus)
            .semantics { contentDescription = label }
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Escape) {
                    if (event.type == KeyEventType.KeyDown) onEscape()
                    return@onPreviewKeyEvent true
                }
                if (event.key != Key.Enter && event.key != Key.NumPadEnter) return@onPreviewKeyEvent false
                if (event.type == KeyEventType.KeyDown) {
                    if (event.isShiftPressed) take(value.withNewLine()) else onEnter(event.isMetaPressed || event.isCtrlPressed)
                }
                true
            },
    )
}

private fun TextFieldValue.withNewLine() = TextFieldValue(
    text = text.replaceRange(selection.min, selection.max, "\n"),
    selection = TextRange(selection.min + 1),
)

/** Keys standing in the lower edge of a frame. */
@Composable
private fun BoxScope.EdgeKeys(cell: Dp, keys: @Composable () -> Unit) {
    Row(Modifier.align(Alignment.BottomEnd).padding(end = cell).background(OtTheme.colors.background02)) { keys() }
}

/** A word that is pressed: a line high to the eye, a pointer's target to the hand. */
@Composable
private fun TextKey(
    word: String,
    tooltip: String,
    onClick: () -> Unit,
    style: TextStyle,
    cell: Dp,
    isStrong: Boolean = false,
) {
    val colors = OtTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    OtTooltip(tooltip) {
        Box(
            Modifier
                .defaultMinSize(minWidth = OtTheme.metrics.targetMin, minHeight = OtTheme.metrics.targetMin)
                .hoverable(interaction)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
                .padding(horizontal = cell),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                word,
                style = style.copy(
                    color = if (isHovered || isStrong) colors.content01 else colors.content05,
                    textDecoration = if (isHovered) TextDecoration.Underline else TextDecoration.None,
                ),
            )
        }
    }
}

private const val FRAME_CELLS = 100
private val FIELD_MOST = 160.dp
private val LIST_MOST = 180.dp
