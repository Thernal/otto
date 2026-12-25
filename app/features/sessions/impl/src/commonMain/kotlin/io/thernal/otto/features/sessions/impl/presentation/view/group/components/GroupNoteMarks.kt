package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalMark
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalMarks
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalSight
import io.thernal.otto.core.protocol.reply.linesShown
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Which of what the agent said each of the terminal's lines in sight shows, by the line's number there. */
@Composable
internal fun rememberLinesShown(
    notes: GroupNotesState,
    sight: OtTerminalSight?,
    matcher: CoroutineDispatcher = Dispatchers.Default,
): Map<Int, Int> {
    var shown by remember { mutableStateOf(emptyMap<Int, Int>()) }
    val lines = notes.lines
    LaunchedEffect(sight, lines) {
        // The prompt's box is not in what is in sight.
        shown = sight?.let { seen ->
            withContext(matcher) {
                linesShown(rows = seen.rows, lines = lines, input = seen.rows.size)
                    .mapIndexedNotNull { index, line -> line?.let { seen.first + index to it } }
                    .toMap()
            }
        }.orEmpty()
    }
    return shown
}

/** The marks of the comments on the lines [shown]. */
internal fun GroupNotesState.toMarks(shown: Map<Int, Int>): OtTerminalMarks {
    return OtTerminalMarks(
        byLine = shown.mapNotNull { (number, line) ->
            val kind = when {
                line == writing -> OtTerminalMark.Kind.Chosen
                line in sent -> OtTerminalMark.Kind.Sent
                line in comments -> OtTerminalMark.Kind.Kept
                isChoosing -> OtTerminalMark.Kind.Open
                else -> null
            }
            kind?.let { number to OtTerminalMark(kind = it, isFirst = shown[number - 1] != line) }
        }.toMap(),
        // Nothing to choose from yet: the terminal stays as it is.
        isChoosing = isChoosing && lines.isNotEmpty(),
    )
}

/** The line at [number], or the one beside it when a finger missed by a row. */
internal fun Map<Int, Int>.near(number: Int): Int? {
    return this[number] ?: this[number - 1] ?: this[number + 1]
}
