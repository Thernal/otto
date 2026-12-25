package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.ot.OtIconButton
import io.thernal.otto.core.designsystem.foundation.ot.OtSpace
import io.thernal.otto.core.designsystem.foundation.ot.OtTheme
import io.thernal.otto.core.designsystem.foundation.theme.DsPreview
import io.thernal.otto.core.protocol.reply.ReplyLine
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesIntent
import io.thernal.otto.features.sessions.impl.presentation.view.group.notes.contract.GroupNotesState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.jetbrains.compose.resources.stringResource
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.group_notes_add
import otto.features.sessions.impl.generated.resources.group_notes_close
import otto.features.sessions.impl.generated.resources.group_notes_delete
import otto.features.sessions.impl.generated.resources.group_notes_field
import otto.features.sessions.impl.generated.resources.group_notes_line_down
import otto.features.sessions.impl.generated.resources.group_notes_line_up
import otto.features.sessions.impl.generated.resources.group_notes_send_now

/**
 * The comment being written, in place of the terminal's keys: the line it is on, which the arrows change for the one a
 * finger missed, and a frame as the terminal's own prompt has, its keys in the lower edge.
 */
@Composable
internal fun GroupNoteWriting(
    notes: GroupNotesState,
    onIntent: (GroupNotesIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val line = notes.writing ?: return
    val said = notes.lines.getOrNull(line) ?: return
    val text = notes.comments[line].orEmpty()
    val colors = OtTheme.colors
    val style = noteStyle()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background02)
            .padding(horizontal = OtSpace.s8),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "> ${said.raw}",
                style = style.copy(color = colors.content04),
                maxLines = QUOTED,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = OtSpace.s8),
            )
            OtIconButton(
                icon = Lucide.ArrowUp,
                label = stringResource(Res.string.group_notes_line_up),
                onClick = { onIntent(GroupNotesIntent.Move(by = -1)) },
            )
            OtIconButton(
                icon = Lucide.ArrowDown,
                label = stringResource(Res.string.group_notes_line_down),
                onClick = { onIntent(GroupNotesIntent.Move(by = 1)) },
            )
        }
        Box {
            Row(
                modifier = Modifier
                    // The frame's lower edge goes through the middle of its keys.
                    .padding(bottom = OtTheme.metrics.targetMin / 2)
                    .fillMaxWidth()
                    .border(
                        width = Edge,
                        color = colors.content03,
                        shape = RoundedCornerShape(OtTheme.metrics.radiusXs),
                    )
                    .padding(horizontal = OtSpace.s8)
                    .padding(top = OtSpace.s12, bottom = OtTheme.metrics.targetMin / 2),
            ) {
                BasicText(text = "❯ ", style = style)
                GroupNoteField(
                    text = text,
                    placeholder = stringResource(Res.string.group_notes_field),
                    onType = { typed -> onIntent(GroupNotesIntent.Type(text = typed)) },
                    isTakingFocus = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = OtSpace.s8)
                    .background(colors.background02),
            ) {
                if (text.isBlank()) {
                    GroupNoteKey(
                        word = stringResource(Res.string.group_notes_close),
                        onClick = { onIntent(GroupNotesIntent.Keep) },
                    )
                } else {
                    GroupNoteKey(
                        word = stringResource(Res.string.group_notes_delete),
                        onClick = { onIntent(GroupNotesIntent.Delete(line = line)) },
                    )
                    GroupNoteKey(
                        word = stringResource(Res.string.group_notes_send_now),
                        onClick = { onIntent(GroupNotesIntent.SendOne(line = line)) },
                    )
                    GroupNoteKey(
                        word = stringResource(Res.string.group_notes_add),
                        onClick = { onIntent(GroupNotesIntent.Keep) },
                        isStrong = true,
                    )
                }
            }
        }
    }
}

private const val QUOTED = 2
private val Edge = 1.dp

@DsPreview
@Composable
private fun Preview() {
    GroupNoteWriting(
        notes = GroupNotesState(
            lines = persistentListOf(ReplyLine(raw = "Drop the old columns.", text = "Drop the old columns.")),
            comments = persistentMapOf(0 to "Write both for two releases."),
            writing = 0,
        ),
        onIntent = {},
    )
}
