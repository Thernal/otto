package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import com.composables.icons.lucide.ArrowDownToLine
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalFrame
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalScreen
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalScroll
import io.thernal.otto.core.designsystem.components.ot.terminal.OtTerminalSight
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.contract.GroupState
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesIntent
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_empty
import otto.features.sessions.impl.generated.resources.group_no_agents
import otto.features.sessions.impl.generated.resources.group_to_end
import otto.features.sessions.impl.generated.resources.group_unreached

/** The shown agent's terminal, or what there is instead of it; a key back to its end while it is looked at further up. */
@Composable
internal fun GroupScreen(
    group: GroupState,
    isFocused: Boolean,
    onIntent: (GroupIntent) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    scroll: OtTerminalScroll = remember(group.selected) { OtTerminalScroll() },
) {
    val notes = group.notes
    var sight by remember(group.selected) { mutableStateOf<OtTerminalSight?>(null) }
    val shown = rememberLinesShown(notes = notes, sight = sight)
    val isMarked = notes.isChoosing || notes.comments.isNotEmpty()
    Box(modifier = modifier) {
        // Laid out before its first frame too: the room it has is what its computer draws that frame in.
        OtTerminalScreen(
            frame = group.frame ?: EmptyFrame,
            textSize = group.textSize,
            typed = group.typed,
            isFocused = isFocused,
            scroll = scroll,
            history = group.history,
            isScrolledThere = group.isScrolledThere,
            onHistory = { lines -> onIntent(GroupIntent.LookBack(lines = lines)) },
            onSize = { cols, rows -> onIntent(GroupIntent.Resize(cols = cols, rows = rows)) },
            onScroll = { lines -> onIntent(GroupIntent.Scroll(steps = lines)) },
            onTap = onTap,
            onTextSize = { size -> onIntent(GroupIntent.ResizeText(size = size)) },
            marks = remember(notes, shown) { notes.toMarks(shown = shown) },
            onSight = { seen: OtTerminalSight -> sight = seen }.takeIf { isMarked },
            onLine = { number ->
                shown.near(number = number)?.let { line ->
                    onIntent(GroupIntent.Note(intent = GroupNotesIntent.Write(line = line)))
                }
            },
            modifier = Modifier.fillMaxSize().alpha(
                if (group.isStale) {
                    STALE
                } else {
                    1f
                },
            ),
        )
        if (group.frame == null) {
            BasicText(
                text = stringResource(
                    when {
                        group.selected == null -> Res.string.group_no_agents
                        group.isUnreached -> Res.string.group_unreached
                        else -> Res.string.group_empty
                    },
                ),
                style = OtTheme.type.small.copy(color = OtTheme.colors.content04),
                modifier = Modifier.align(Alignment.Center).padding(OtSpace.s24),
            )
        }
        val back = group.frame?.back ?: 0
        // While a comment is written its line is held in sight.
        if (notes.writing == null && (back > 0 || !scroll.isAtEnd)) {
            OtIconButton(
                icon = Lucide.ArrowDownToLine,
                label = stringResource(Res.string.group_to_end),
                onClick = {
                    scroll.toEnd()
                    if (back > 0) {
                        onIntent(GroupIntent.ScrollToEnd)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(OtSpace.s12)
                    .background(
                        color = OtTheme.colors.background05,
                        shape = RoundedCornerShape(OtTheme.metrics.radiusSm),
                    ),
            )
        }
    }
}

/** An earlier look at the terminal, until its computer draws it anew. */
private const val STALE = 0.5f
private val EmptyFrame = OtTerminalFrame(text = "", cols = 0, rows = 0)
