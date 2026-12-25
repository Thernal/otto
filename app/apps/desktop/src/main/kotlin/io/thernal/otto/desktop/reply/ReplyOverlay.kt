package io.thernal.otto.desktop.reply

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.OtTooltip
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.protocol.reply.ReplyLine
import io.thernal.otto.core.protocol.reply.inputRow
import io.thernal.otto.core.protocol.reply.linesShown
import io.thernal.otto.desktop.home.HomeTerm
import io.thernal.otto.desktop.home.SwingOpenings
import io.thernal.otto.desktop.home.TermLook
import io.thernal.otto.desktop.home.TermSession
import java.awt.Rectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * The comments on what the agent of [term] said, any of it on the screen, over its terminal: a + at the edge of the line the mouse is on, the
 * comment being written under its line, a mark by the lines with one, and over the agent's own prompt the one that sends
 * them. Everywhere else the mouse and the keys stay the terminal's. The terminal stands [left] and [top] in this one's room.
 */
@Composable
fun ReplyOverlay(
    session: TermSession,
    term: HomeTerm,
    replies: Replies,
    left: Dp,
    top: Dp,
    modifier: Modifier = Modifier,
) {
    var matched by remember(session) { mutableStateOf<Matched?>(null) }
    var over by remember(session) { mutableStateOf<Int?>(null) }
    val focus = LocalFocusManager.current
    val reply = replies.of(term)
    LaunchedEffect(term.key, term.state, term.finishedAt) { replies.read(term) }
    DisposableEffect(session, term.key) {
        session.hooks?.onHover = { over = it }
        session.hooks?.onPress = {
            replies.of(term)?.takeIf { it.isTyping }?.let {
                it.leave()
                it.isPromptFocused = false
                focus.clearFocus()
            }
        }
        onDispose { session.hooks?.clear() }
    }
    ScreenLooks(session, reply?.lines.orEmpty()) { matched = it }
    val (screen, shown) = matched ?: return
    if (screen.cellHeight == 0) return
    RereadUnknown(over, screen, shown) { replies.read(term) }
    if (reply == null) return
    ReplyLayer(
        reply = reply,
        screen = screen,
        shown = shown,
        over = over,
        isAsking = term.state.isOwners,
        actions = NoteActions(onSendOne = { replies.sendOne(term, it) }, onSendAll = { replies.sendAll(term) }),
        openings = session.openings,
        left = left,
        top = top,
        modifier = modifier,
    )
}

/** What lies over the terminal's [screen], whose rows are the reply's lines [shown]; the mouse is on the row [over]. */
@Composable
internal fun ReplyLayer(
    reply: Reply,
    screen: TermLook,
    shown: List<Int?>,
    over: Int?,
    isAsking: Boolean,
    actions: NoteActions,
    openings: SwingOpenings,
    left: Dp,
    top: Dp,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val growth = screen.cellHeight / CELL_HEIGHT
    var room by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val opening = @Composable { key: String ->
        DisposableEffect(openings, key) { onDispose { openings.close(key) } }
        Modifier.onGloballyPositioned { at ->
            val box = room?.takeIf { it.isAttached }?.localBoundingBoxOf(at) ?: return@onGloballyPositioned
            with(density) {
                openings.open(
                    key,
                    Rectangle((box.left.toDp() - left).value.toInt(), (box.top.toDp() - top).value.toInt(), box.width.toDp().value.toInt(), box.height.toDp().value.toInt()),
                )
            }
        }
    }
    Box(modifier.fillMaxSize().onGloballyPositioned { room = it }) {
        CompositionLocalProvider(LocalDensity provides Density(density = density.density, fontScale = density.fontScale * growth)) {
            val style = OtTheme.type.code
            val cell = screen.cellWidth.dp
            val height = screen.cellHeight.dp
            val edge = left + screen.inset.dp + cell * SIGN_CELLS
            shown.forEachIndexed { row, line ->
                if (line == null || (line !in reply.sent && line !in reply.unsent && line != reply.writing)) return@forEachIndexed
                val y = top + height * row
                if (line !in reply.sent) {
                    Box(Modifier.offset(y = y).fillMaxWidth().height(height).background(OtTheme.colors.tint(OtTheme.colors.interactive01, NOTED_PERCENT)))
                }
                if (shown.indexOf(line) == row) {
                    val isSent = line in reply.sent
                    Mark(
                        sign = if (isSent) "✓" else "❯",
                        words = if (isSent) "Sent: " + reply.comments[line] else reply.comments[line].orEmpty().ifBlank { "Your comment" },
                        onClick = if (isSent) null else ({ reply.write(line) }),
                        modifier = Modifier.offset(y = y).width(edge).height(height).then(opening("mark-$row")),
                    )
                }
            }
            HoverPlus(over, shown, reply, Modifier.width(edge).height(height).then(opening("plus"))) { row -> top + height * row }
            reply.writing?.let { line ->
                val rows = shown.indices.filter { shown[it] == line }
                // Scrolled away, it stays where its line was last.
                var place by remember(line) { mutableStateOf(0 to 0) }
                if (rows.isNotEmpty()) place = rows.first() to rows.last()
                Box(Modifier.underLine(above = top + height * place.first, below = top + height * (place.second + 1), left = edge, right = OtSpace.s16)) {
                    Box(opening("note").background(OtTheme.colors.background02).wholeRows(height)) { LineNote(reply, line, actions, style, cell) }
                }
            }
            // A question's menu stands where the prompt would.
            if (reply.drafts.isNotEmpty() && !isAsking) {
                val floor = inputRow(screen.rows)?.let { top + height * it }
                Box(Modifier.upTo(floor)) {
                    Box(opening("prompt").background(OtTheme.colors.background02).wholeRows(height, isFromBottom = true)) { DraftsPrompt(reply, actions, style, cell) }
                }
            }
        }
    }
}

/** A terminal's [screen], and which of the lines each of its rows shows. */
private data class Matched(val screen: TermLook, val shown: List<Int?>)

/**
 * Gives [onLook] the terminal's screen, matched with [lines], when it changed, a few times a second at most. A long
 * session has thousands of lines: they are matched off the window's own thread.
 */
@Composable
private fun ScreenLooks(session: TermSession, lines: List<ReplyLine>, onLook: (Matched) -> Unit) {
    LaunchedEffect(session, lines) {
        val changes = Channel<Unit>(Channel.CONFLATED)
        session.hooks?.onScreen = { changes.trySend(Unit) }
        changes.trySend(Unit)
        var last: TermLook? = null
        for (change in changes) {
            val look = session.look()
            if (look != null && look != last) {
                last = look
                onLook(Matched(look, withContext(Dispatchers.Default) { linesShown(look.rows, lines) }))
            }
            delay(LOOK_EVERY_MS)
        }
    }
}

/** What stands under the mouse and is no known line may be what the agent said since it was last read. */
@Composable
private fun RereadUnknown(over: Int?, screen: TermLook, shown: List<Int?>, onRead: suspend () -> Unit) {
    var readAt by remember { mutableStateOf(0L) }
    val isUnknown = over != null && shown.getOrNull(over) == null && screen.rows.getOrNull(over)?.isNotBlank() == true
    LaunchedEffect(isUnknown, over) {
        val now = System.currentTimeMillis()
        if (isUnknown && now - readAt > READ_EVERY_MS) {
            readAt = now
            onRead()
        }
    }
}

/** The + at the edge of the line the mouse is on; it stays while the mouse is on itself. */
@Composable
private fun HoverPlus(
    over: Int?,
    shown: List<Int?>,
    reply: Reply,
    modifier: Modifier,
    yOf: (Int) -> Dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val isOnPlus by interaction.collectIsHoveredAsState()
    var row by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(over, isOnPlus) {
        if (over == null && !isOnPlus) delay(LEAVE_MS)
        if (over != null || !isOnPlus) row = over
    }
    val at = row ?: return
    val line = shown.getOrNull(at) ?: return
    if (line == reply.writing || line in reply.sent || line in reply.unsent) return
    Box(
        Modifier
            .offset(y = yOf(at))
            .then(modifier)
            .background(OtTheme.colors.background04)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button) { reply.write(line) }
            .semantics { contentDescription = "Comment on this line" },
        contentAlignment = Alignment.Center,
    ) {
        BasicText("+", style = OtTheme.type.code.copy(color = OtTheme.colors.content01))
    }
}

/** The mark at the edge of a line with a comment: its words in the tooltip, the comment open again on a press. */
@Composable
private fun Mark(sign: String, words: String, onClick: (() -> Unit)?, modifier: Modifier) {
    val colors = OtTheme.colors
    Box(modifier) {
        OtTooltip(words) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.background02)
                    .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
                    .semantics { contentDescription = words },
                contentAlignment = Alignment.Center,
            ) {
                BasicText(sign, style = OtTheme.type.code.copy(color = if (onClick == null) colors.successText else colors.interactive03))
            }
        }
    }
}

/** Makes its content as high as whole rows of the terminal: it covers a row or leaves it, never a half. */
private fun Modifier.wholeRows(row: Dp, isFromBottom: Boolean = false): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    val one = row.roundToPx().coerceAtLeast(1)
    val height = (content.height + one - 1) / one * one
    layout(content.width, height) { content.place(0, if (isFromBottom) height - content.height else 0) }
}

/** Puts its content under a line that ends at [below], or over one that begins at [above] when there is no room under it. */
private fun Modifier.underLine(above: Dp, below: Dp, left: Dp, right: Dp): Modifier = layout { measurable, constraints ->
    val width = (constraints.maxWidth - (left + right).roundToPx()).coerceAtLeast(0)
    val content = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = width))
    layout(constraints.maxWidth, constraints.maxHeight) {
        val under = below.roundToPx()
        val y = if (under + content.height <= constraints.maxHeight) under else above.roundToPx() - content.height
        content.place(left.roundToPx(), y.coerceAtLeast(0))
    }
}

/** Puts its content so that it ends at [floor], or at the bottom of its room. */
private fun Modifier.upTo(floor: Dp?): Modifier = layout { measurable, constraints ->
    val content = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(constraints.maxWidth, constraints.maxHeight) {
        content.place(0, ((floor?.roundToPx() ?: constraints.maxHeight) - content.height).coerceAtLeast(0))
    }
}

private const val SIGN_CELLS = 2
private const val NOTED_PERCENT = 14
private const val LOOK_EVERY_MS = 60L
private const val READ_EVERY_MS = 3_000L
private const val LEAVE_MS = 150L

/** The height of a terminal's row at the text's own size. */
private const val CELL_HEIGHT = 22f
