package io.thernal.otto.desktop.reply

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.OtTooltip
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.desktop.home.HomeChords
import io.thernal.otto.desktop.home.after

/** The comment on line [number], in a frame as the terminal's prompt has: being written, kept, or sent. */
@Composable
internal fun LineNote(reply: Reply, number: Int, actions: ReplyActions, style: TextStyle, cell: Dp) {
    val colors = OtTheme.colors
    val isWriting = reply.writing == number
    val isSent = number in reply.sent
    val text = reply.comments[number].orEmpty()
    if (!isWriting && text.isBlank()) return
    val shape = RoundedCornerShape(OtTheme.metrics.radiusXs)
    val edge = if (isWriting) colors.content02 else if (isSent) colors.border02 else colors.content06
    val words = style.copy(color = if (isSent) colors.content05 else colors.content01)
    Box(
        Modifier
            .padding(start = cell * (NUMBER_CELLS + GAP_CELLS), top = OtSpace.s10, bottom = OtSpace.s6)
            .widthIn(max = cell * FRAME_CELLS)
            .fillMaxWidth(),
    ) {
        Row(
            Modifier
                .padding(bottom = OtTheme.metrics.targetMin / 2)
                .fillMaxWidth()
                .border(1.dp, edge, shape)
                .padding(horizontal = cell, vertical = OtSpace.s10),
        ) {
            BasicText(if (isSent) "✓ " else "❯ ", style = words)
            if (isWriting) {
                NoteField(
                    text = text,
                    label = "Comment on line $number",
                    onType = { reply.type(number, it) },
                    onEnter = { isCommand -> if (isCommand) actions.onSendOne(number) else reply.leave() },
                    style = words,
                    modifier = Modifier.weight(1f),
                )
            } else {
                BasicText(text.trim(), style = words, modifier = Modifier.weight(1f).semantics { if (isSent) contentDescription = "Sent: $text" })
            }
        }
        when {
            isWriting -> EdgeKeys(cell) {
                TextKey("send now", HomeChords.Done.after("Send this one alone, now"), { actions.onSendOne(number) }, style, cell)
                TextKey("add", "Keep it, to send with the others  ↵", { reply.leave() }, style, cell)
            }
            !isSent -> EdgeKeys(cell) {
                TextKey("send now", "Send this one alone, now", { actions.onSendOne(number) }, style, cell)
                TextKey("edit", "Edit the comment on line $number", { reply.write(number) }, style, cell)
                TextKey("delete", "Delete the comment on line $number", { reply.remove(number) }, style, cell)
            }
        }
    }
}

/** The prompt under the page: how many comments wait, and the owner's own words to go before them. */
@Composable
internal fun DraftsPrompt(reply: Reply, actions: ReplyActions, style: TextStyle, cell: Dp, onFocus: (Boolean) -> Unit) {
    val colors = OtTheme.colors
    val count = reply.drafts.size
    val comments = if (count == 1) "1 comment" else "$count comments"
    var isFocused by remember { mutableStateOf(false) }
    val rule = if (isFocused) colors.content02 else colors.content06
    val words = style.copy(color = colors.content01)
    Box(Modifier.fillMaxWidth().padding(start = OtSpace.s8, end = OtSpace.s16, top = OtSpace.s8, bottom = OtSpace.s6)) {
        Row(
            Modifier
                .padding(bottom = OtTheme.metrics.targetMin / 2)
                .fillMaxWidth()
                .drawBehind {
                    drawLine(rule, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx())
                    drawLine(rule, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                }
                .padding(horizontal = cell, vertical = OtSpace.s10),
        ) {
            BasicText("❯ [$comments] ", style = words)
            Box(Modifier.weight(1f)) {
                if (reply.words.isEmpty()) BasicText("Add a message, or just send", style = style.copy(color = colors.content05))
                NoteField(
                    text = reply.words,
                    label = "Words to send with the $comments",
                    onType = { reply.words = it },
                    onEnter = { actions.onSendAll() },
                    style = words,
                    isTakingFocus = false,
                    modifier = Modifier.fillMaxWidth().onFocusChanged {
                        isFocused = it.isFocused
                        onFocus(it.isFocused)
                        if (it.isFocused) reply.leave()
                    },
                )
            }
        }
        EdgeKeys(cell) {
            val label = if (count == 1) "send" else "send all"
            TextKey(label, HomeChords.SendComments.after("One message: your words, then each line with its comment"), actions.onSendAll, style, cell)
        }
    }
}

/** A text being written: Enter is [onEnter], with the command key held or not; Shift and Enter start a new line. */
@Composable
private fun NoteField(
    text: String,
    label: String,
    onType: (String) -> Unit,
    onEnter: (isCommand: Boolean) -> Unit,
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
private fun TextKey(word: String, tooltip: String, onClick: () -> Unit, style: TextStyle, cell: Dp) {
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
                    color = if (isHovered) colors.content01 else colors.content05,
                    textDecoration = if (isHovered) TextDecoration.Underline else TextDecoration.None,
                ),
            )
        }
    }
}

private const val FRAME_CELLS = 100
private val FIELD_MOST = 200.dp
