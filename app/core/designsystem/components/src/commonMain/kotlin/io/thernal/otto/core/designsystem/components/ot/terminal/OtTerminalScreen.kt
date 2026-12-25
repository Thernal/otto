package io.thernal.otto.core.designsystem.components.ot.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate

/**
 * A terminal that runs elsewhere, drawn cell by cell as its program drew it. The room it has is told in cells
 * ([onSize]), the keyboard's height left out, so that its program is not drawn anew each time the keyboard comes; while
 * it is up, the part around the cursor shows. A swipe goes through the lines known here, [history] and what was written
 * since: [scroll] is where, one for each terminal. More of them, or anew, are asked for with [onHistory]. A program that
 * gives none ([isScrolledThere]) is told by how many lines to scroll ([onScroll], negative toward older ones). Two fingers
 * change the text's size ([onTextSize]), a tap is [onTap], a long press selects. [typed]: what was typed and is not in
 * the frame yet. What is in sight is told to [onSight], where someone reads it; [marks] stand on its lines, and while
 * one is to be chosen a tap is [onLine].
 */
@Composable
fun OtTerminalScreen(
    frame: OtTerminalFrame,
    textSize: Float,
    isFocused: Boolean,
    onSize: (cols: Int, rows: Int) -> Unit,
    onScroll: (lines: Int) -> Unit,
    onTap: () -> Unit,
    onTextSize: (Float) -> Unit,
    modifier: Modifier = Modifier,
    typed: OtTerminalTyped = OtTerminalTyped(),
    scroll: OtTerminalScroll = remember { OtTerminalScroll() },
    history: OtTerminalHistory? = null,
    onHistory: (lines: Int) -> Unit = {},
    isScrolledThere: Boolean = false,
    marks: OtTerminalMarks = NoMarks,
    onSight: ((OtTerminalSight) -> Unit)? = null,
    onLine: (number: Int) -> Unit = {},
) {
    val colors = OtTheme.colors
    val own = OtTerminalColors(ground = colors.background01, cursor = colors.content01, typed = colors.content03)
    val drawing = rememberTerminalDrawing(
        frame = frame,
        typed = typed,
        colors = colors,
        history = history,
        scroll = scroll,
    )
    SideEffect {
        scroll.isTold = isScrolledThere
        scroll.onTold = onScroll
    }
    OtTerminalAsks(scroll = scroll, drawing = drawing, history = history, onHistory = onHistory)
    OtTerminalSees(scroll = scroll, drawing = drawing, onSight = onSight)
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLine by rememberUpdatedState(onLine)
    val isChoosing by rememberUpdatedState(marks.isChoosing)
    val currentOnTextSize by rememberUpdatedState(onTextSize)
    // The size under the fingers, the kept one after they leave.
    var size by remember(textSize) { mutableFloatStateOf(textSize) }

    BoxWithConstraints(
        modifier = modifier
            .background(own.ground)
            .padding(horizontal = OtSpace.s8, vertical = OtSpace.s4)
            .clipToBounds()
            .terminalPinch(
                onZoom = { by -> size = (size * by).coerceIn(TEXT_SMALLEST, TEXT_LARGEST) },
                onEnd = { currentOnTextSize(size) },
            ),
    ) {
        val asked = rememberTerminalCell(terminalStyle(code = OtTheme.type.code, size = size.sp))
        val cols = (constraints.maxWidth / asked.width).toInt().coerceIn(COLS_LEAST, COLS_MOST)
        // The most it had at this width: the keyboard takes room and gives it back.
        var tallest by remember(constraints.maxWidth) { mutableIntStateOf(constraints.maxHeight) }
        if (constraints.maxHeight > tallest) {
            tallest = constraints.maxHeight
        }
        val fit = (tallest / asked.height).toInt().coerceIn(ROWS_LEAST, ROWS_MOST)
        val currentOnSize by rememberUpdatedState(onSize)
        LaunchedEffect(cols, fit, textSize == size) {
            if (textSize == size) {
                currentOnSize(cols, fit)
            }
        }

        val shown = drawing.frame
        // A frame wider than asked (its computer did not make it narrower yet) is drawn smaller, never broken.
        val drawnSize = if (shown.cols > cols) {
            (size * cols / shown.cols).coerceAtLeast(TEXT_SMALLEST)
        } else {
            size
        }
        val style = terminalStyle(code = OtTheme.type.code, size = drawnSize.sp)
        val cell = rememberTerminalCell(style)
        val height = shown.rows * cell.height
        val hidden = (height - constraints.maxHeight).coerceAtLeast(0f)
        // The end shows, unless the cursor is above it; whole lines, so none is cut at the top.
        val above = min(ceil(hidden / cell.height), ((shown.cursor?.y ?: shown.rows) - 1f).coerceAtLeast(0f))
        val top = above * cell.height
        SideEffect {
            scroll.lineHeight = cell.height
            scroll.hidden = above.toInt().coerceAtMost(drawing.past.moving)
        }

        val currentTop by rememberUpdatedState(top)
        LaunchedEffect(scroll, marks.chosen, above) {
            marks.chosen?.let(scroll::reveal) ?: scroll.conceal()
        }

        SelectionContainer(
            modifier = Modifier
                .fillMaxSize()
                .scrollable(state = scroll.state, orientation = Orientation.Vertical)
                .pointerInput(scroll) {
                    detectTapGestures { at ->
                        if (isChoosing) {
                            scroll.lineAt(y = at.y + currentTop)?.let { number -> currentOnLine(number) }
                        } else {
                            currentOnTap()
                        }
                    }
                },
        ) {
            Column(
                modifier = Modifier
                    .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    .offset { IntOffset(x = 0, y = -top.roundToInt()) },
            ) {
                val line = @Composable { index: Int, row: OtTerminalRow ->
                    OtTerminalLine(
                        row = row,
                        columns = maxOf(shown.cols, cols),
                        cell = cell,
                        style = style,
                        cursor = shown.cursor?.takeIf { cursor -> cursor.y == index }?.let { cursor ->
                            val back = min(drawing.typed.back, row.writtenBefore(column = cursor.x))
                            val column = cursor.x - back
                            OtTerminalCursorState(
                                column = column,
                                typed = drawing.typed.text.take((shown.cols - column - 1).coerceAtLeast(0)),
                                back = back,
                                isFocused = isFocused,
                            )
                        },
                        colors = own,
                        mark = marks.styleOf(
                            number = (drawing.past.first + index).takeIf { index < drawing.past.moving },
                            colors = colors,
                        ),
                    )
                }
                OtTerminalMoving(scroll = scroll, drawing = drawing, lineHeight = cell.height, line = line)
                for (index in drawing.past.moving until shown.rows) {
                    key(index) {
                        line(index, drawing.rows.getOrNull(index) ?: BlankTerminalRow)
                    }
                }
            }
        }
    }
}

/**
 * Asks for the lines over the screen as the finger goes for them: when there are none, when some between them are not
 * known, and for all there may be when it comes near the first.
 */
@Composable
private fun OtTerminalAsks(
    scroll: OtTerminalScroll,
    drawing: OtTerminalDrawing,
    history: OtTerminalHistory?,
    onHistory: (lines: Int) -> Unit,
) {
    val currentOnHistory by rememberUpdatedState(onHistory)
    val lines by rememberUpdatedState(history?.lines ?: OT_TERMINAL_HISTORY)
    val isKnown by rememberUpdatedState(history?.cols == drawing.frame.cols && drawing.past.isWhole)
    LaunchedEffect(scroll) {
        snapshotFlow {
            when {
                !scroll.state.isScrollInProgress -> null
                !isKnown -> lines
                scroll.left < HISTORY_AHEAD && lines < HISTORY_MOST -> HISTORY_MOST
                else -> null
            }
        }.collect { asked -> asked?.let { currentOnHistory(it) } }
    }
}

/** Tells what is in sight, a few times a second at most, as it is drawn anew or scrolled. */
@Composable
private fun OtTerminalSees(
    scroll: OtTerminalScroll,
    drawing: OtTerminalDrawing,
    onSight: ((OtTerminalSight) -> Unit)?,
) {
    val current by rememberUpdatedState(drawing)
    val currentOnSight by rememberUpdatedState(onSight)
    if (onSight != null) {
        LaunchedEffect(scroll) {
            snapshotFlow { scroll.sight(current) }.conflate().collect { sight ->
                currentOnSight?.invoke(sight)
                delay(SeesEvery)
            }
        }
    }
}

/** The lines the program scrolls, as far from their place as [scroll] is; those over them are drawn when in sight. */
@Composable
private fun OtTerminalMoving(
    scroll: OtTerminalScroll,
    drawing: OtTerminalDrawing,
    lineHeight: Float,
    line: @Composable (index: Int, row: OtTerminalRow) -> Unit,
) {
    val past = drawing.past
    val lines by remember(scroll, past) { derivedStateOf { scroll.lines(past) } }
    Box(
        modifier = Modifier
            .height(with(LocalDensity.current) { (past.moving * lineHeight).toDp() })
            .clipToBounds(),
    ) {
        Column(
            modifier = Modifier
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .offset { IntOffset(x = 0, y = scroll.offset(past = past, lines = lines)) },
        ) {
            for (index in lines) {
                // By the line, not by its place: one that moved is not drawn anew.
                key(past.first + index) {
                    line(index, past.line(index = index, rows = drawing.rows) ?: BlankTerminalRow)
                }
            }
        }
    }
}

/** The terminal's text size to begin with, in `sp`: about 57 characters across a phone. */
const val OT_TERMINAL_TEXT = 11.5f

/** So many lines are asked for when a terminal opens; all there may be once a swipe has only [HISTORY_AHEAD] left. */
const val OT_TERMINAL_HISTORY = 600
private val SeesEvery = 120.milliseconds
private val NoMarks = OtTerminalMarks()
private const val HISTORY_MOST = 2000
private const val HISTORY_AHEAD = 200

private const val TEXT_SMALLEST = 6f
private const val TEXT_LARGEST = 20f
private const val COLS_LEAST = 20
private const val COLS_MOST = 300
private const val ROWS_LEAST = 5
private const val ROWS_MOST = 200

@DsPreview
@Composable
private fun Preview() {
    OtTerminalScreen(
        frame = OtTerminalFrame(
            text = "\u001b[38;5;114m⏺\u001b[39m Read 7 files\n" +
                "  ⎿  Added \u001b[1m142\u001b[22m lines\n\n❯ run the tests",
            cols = 48,
            rows = 8,
            cursor = OtTerminalFrame.Cursor(x = 15, y = 3),
        ),
        textSize = OT_TERMINAL_TEXT,
        isFocused = true,
        onSize = { _, _ -> },
        onScroll = {},
        onTap = {},
        onTextSize = {},
    )
}
