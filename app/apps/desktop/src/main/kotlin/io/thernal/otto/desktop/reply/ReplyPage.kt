package io.thernal.otto.desktop.reply

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.foundation.ot.OtColors
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.ot.OtType
import kotlinx.coroutines.flow.first

/** What the reply's page asks for: one comment sent, by its line, or all of them. */
class ReplyActions(
    val onSendOne: (Int) -> Unit,
    val onSendAll: () -> Unit,
)

/**
 * An agent's last reply as its terminal writes it, its lines numbered: a line pressed opens a comment under it. With a
 * comment kept, a prompt under the page sends them all. [growth] is how much bigger than its own size the text is.
 */
@Composable
fun ReplyPage(
    reply: Reply?,
    problem: String?,
    growth: Float,
    actions: ReplyActions,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density = density.density, fontScale = density.fontScale * growth)) {
        val style = OtTheme.type.code.copy(color = OtTheme.colors.content02)
        val cell = cellWidth(style)
        Column(modifier.background(OtTheme.colors.background02)) {
            if (reply == null || reply.lines.isEmpty()) {
                BasicText(
                    problem ?: if (reply == null) "Reading its last reply…" else "It has said nothing yet.",
                    style = style.copy(color = OtTheme.colors.content05),
                    modifier = Modifier.padding(OtSpace.s16),
                )
            } else {
                ReplyLines(reply, actions, style, cell, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ReplyLines(
    reply: Reply,
    actions: ReplyActions,
    style: TextStyle,
    cell: Dp,
    modifier: Modifier = Modifier,
) {
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }
    var isPromptFocused by remember { mutableStateOf(false) }
    var isPageFocused by remember { mutableStateOf(false) }
    LaunchedEffect(reply) { list.showLine(reply.at) }
    // The keyboard is the page's again once a comment is closed, unless the prompt took it.
    LaunchedEffect(reply, reply.writing) { if (reply.writing == null && !isPromptFocused) focus.requestFocus() }
    LaunchedEffect(reply.at) { if (isPageFocused) list.keepInSight(reply.at) }
    Box(
        modifier
            .focusRequester(focus)
            .onFocusChanged { isPageFocused = it.isFocused }
            .onKeyEvent { event -> isPageFocused && event.type == KeyEventType.KeyDown && reply.takeKey(event.key) }
            .focusable(),
    ) {
        SelectionContainer {
            LazyColumn(
                state = list,
                contentPadding = PaddingValues(start = OtSpace.s8, end = OtSpace.s16, top = OtSpace.s14, bottom = OtSpace.s32),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(reply.lines) { index, line ->
                    val number = index + 1
                    Column {
                        LineRow(
                            line = line,
                            number = number,
                            isNoted = number in reply.unsent || reply.writing == number,
                            isAt = isPageFocused && reply.at == number,
                            hasGap = line.isApart && index > 0,
                            onClick = { reply.write(number) },
                            style = style,
                            cell = cell,
                        )
                        DisableSelection { LineNote(reply, number, actions, style, cell) }
                    }
                }
            }
        }
    }
    if (reply.drafts.isNotEmpty()) {
        DraftsPrompt(reply, actions, style, cell, onFocus = { isPromptFocused = it })
    } else {
        LaunchedEffect(Unit) { isPromptFocused = false }
    }
}

@Composable
private fun LineRow(
    line: ReplyLine,
    number: Int,
    isNoted: Boolean,
    isAt: Boolean,
    hasGap: Boolean,
    onClick: () -> Unit,
    style: TextStyle,
    cell: Dp,
) {
    val colors = OtTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val isHovered by interaction.collectIsHoveredAsState()
    val isLit = isHovered || isAt
    val text = remember(line, colors) { line.drawn(colors) }
    Column {
        if (hasGap) BasicText("", style = style)
        Row(
            Modifier
                .fillMaxWidth()
                .background(if (isNoted) colors.tint(colors.interactive01, NOTED_PERCENT) else if (isLit) colors.overlay05 else Color.Transparent)
                .hoverable(interaction)
                .clickable(interactionSource = interaction, indication = null, onClickLabel = "Comment on line $number", onClick = onClick),
        ) {
            DisableSelection {
                BasicText(
                    if (isLit) "+" else "$number",
                    style = style.copy(color = if (isLit || isNoted) colors.content01 else colors.content05, textAlign = TextAlign.End),
                    modifier = Modifier.width(cell * NUMBER_CELLS),
                )
                BasicText(line.lead, style = style.copy(color = colors.content05), modifier = Modifier.padding(start = cell * GAP_CELLS))
            }
            BasicText(text, style = if (isNoted) style.copy(color = colors.content01) else style, modifier = Modifier.weight(1f))
        }
    }
}

/** The line as it is drawn: a heading bold, code in the terminal's green. */
private fun ReplyLine.drawn(colors: OtColors): AnnotatedString {
    val whole = when (kind) {
        ReplyKind.Heading -> SpanStyle(color = colors.content01, fontWeight = OtType.Semibold)
        ReplyKind.Code -> SpanStyle(color = colors.ansi[GREEN])
        ReplyKind.Text, ReplyKind.Item -> SpanStyle()
    }
    return buildAnnotatedString {
        withStyle(whole) {
            spans().forEach { span ->
                val look = when (span.mark) {
                    ReplySpan.Mark.Plain -> SpanStyle()
                    ReplySpan.Mark.Strong -> SpanStyle(color = colors.content01, fontWeight = FontWeight.SemiBold)
                    ReplySpan.Mark.Code, ReplySpan.Mark.Link -> SpanStyle(color = colors.interactive03)
                }
                withStyle(look) { append(span.text) }
            }
        }
    }
}

/** The arrows go from line to line, Enter writes on the one they are on. */
private fun Reply.takeKey(key: Key): Boolean {
    when (key) {
        Key.DirectionDown -> move(1)
        Key.DirectionUp -> move(-1)
        Key.Enter, Key.NumPadEnter -> write(at)
        else -> return false
    }
    return true
}

/** Puts line [number] a third of the way down, once the page has a height. */
private suspend fun LazyListState.showLine(number: Int) {
    val height = snapshotFlow { layoutInfo.viewportSize.height }.first { it > 0 }
    scrollToItem(index = (number - 1).coerceAtLeast(0), scrollOffset = -height / SHOWN_AT)
}

private suspend fun LazyListState.keepInSight(number: Int) {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == number - 1 }
    val isWhole = item != null && item.offset >= 0 && item.offset + item.size <= layoutInfo.viewportEndOffset
    if (!isWhole) showLine(number)
}

/** The width of a character: all of them are as wide, so the page is counted in them, as a terminal is. */
@Composable
private fun cellWidth(style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(style, density) { with(density) { (measurer.measure("0".repeat(CELLS_MEASURED), style).size.width / CELLS_MEASURED.toFloat()).toDp() } }
}

internal const val NUMBER_CELLS = 4
internal const val GAP_CELLS = 2
private const val NOTED_PERCENT = 14
private const val GREEN = 2
private const val SHOWN_AT = 3
private const val CELLS_MEASURED = 100
