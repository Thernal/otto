package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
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
import otto.features.sessions.impl.generated.resources.group_notes_delete
import otto.features.sessions.impl.generated.resources.group_notes_edit
import otto.features.sessions.impl.generated.resources.group_notes_send_now

/** A comment that waits: the line it is on, what it says, and its keys under them, a finger's width each. */
@Composable
internal fun GroupNoteDraft(
    notes: GroupNotesState,
    line: Int,
    onIntent: (GroupNotesIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = noteStyle()
    Column(modifier = modifier.fillMaxWidth().padding(start = OtSpace.s8, top = OtSpace.s8)) {
        BasicText(
            text = "> ${notes.lines.getOrNull(line)?.raw.orEmpty()}",
            style = style.copy(color = OtTheme.colors.content04),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = notes.comments[line].orEmpty().trim(),
            style = style,
            maxLines = COMMENT_LINES,
            overflow = TextOverflow.Ellipsis,
        )
        Row(modifier = Modifier.align(Alignment.End)) {
            GroupNoteKey(
                word = stringResource(Res.string.group_notes_delete),
                onClick = { onIntent(GroupNotesIntent.Delete(line = line)) },
            )
            GroupNoteKey(
                word = stringResource(Res.string.group_notes_edit),
                onClick = { onIntent(GroupNotesIntent.Write(line = line)) },
            )
            GroupNoteKey(
                word = stringResource(Res.string.group_notes_send_now),
                onClick = { onIntent(GroupNotesIntent.SendOne(line = line)) },
            )
        }
    }
}

private const val COMMENT_LINES = 2

@DsPreview
@Composable
private fun Preview() {
    GroupNoteDraft(
        notes = GroupNotesState(
            lines = persistentListOf(ReplyLine(raw = "Drop the old columns.", text = "Drop the old columns.")),
            comments = persistentMapOf(0 to "Write both for two releases."),
        ),
        line = 0,
        onIntent = {},
    )
}
