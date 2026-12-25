package io.thernal.otto.features.sessions.impl.presentation.view.group.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.thernal.otto.core.designsystem.components.ot.otTopRule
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
import otto.features.sessions.impl.generated.resources.group_notes_many
import otto.features.sessions.impl.generated.resources.group_notes_one
import otto.features.sessions.impl.generated.resources.group_notes_send
import otto.features.sessions.impl.generated.resources.group_notes_send_all
import otto.features.sessions.impl.generated.resources.group_notes_sending
import otto.features.sessions.impl.generated.resources.group_notes_words

/** Over the terminal's keys: how many comments wait, which opens the list of them, and the owner's words before them. */
@Composable
internal fun GroupNoteDrafts(
    notes: GroupNotesState,
    onIntent: (GroupNotesIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = OtTheme.colors
    val isOne = notes.drafts.size == 1
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background02)
            .otTopRule(colors.border02)
            .padding(horizontal = OtSpace.s8),
    ) {
        if (notes.isListed) {
            Column(modifier = Modifier.heightIn(max = LIST_MOST).verticalScroll(rememberScrollState())) {
                notes.drafts.forEach { line -> GroupNoteDraft(notes = notes, line = line, onIntent = onIntent) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(text = "❯", style = noteStyle(), modifier = Modifier.padding(start = OtSpace.s8))
            GroupNoteKey(
                word = if (isOne) {
                    stringResource(Res.string.group_notes_one)
                } else {
                    stringResource(Res.string.group_notes_many, notes.drafts.size)
                },
                onClick = { onIntent(GroupNotesIntent.List) },
                isStrong = true,
            )
            GroupNoteField(
                text = notes.words,
                placeholder = stringResource(Res.string.group_notes_words),
                onType = { typed -> onIntent(GroupNotesIntent.TypeWords(text = typed)) },
                modifier = Modifier.weight(1f),
            )
            GroupNoteKey(
                word = stringResource(
                    when {
                        notes.isSending -> Res.string.group_notes_sending
                        isOne -> Res.string.group_notes_send
                        else -> Res.string.group_notes_send_all
                    },
                ),
                onClick = { onIntent(GroupNotesIntent.SendAll) },
                isStrong = !notes.isSending,
            )
        }
    }
}

private val LIST_MOST = 260.dp

@DsPreview
@Composable
private fun Preview() {
    GroupNoteDrafts(
        notes = GroupNotesState(
            lines = persistentListOf(ReplyLine(raw = "Drop the old columns.", text = "Drop the old columns.")),
            comments = persistentMapOf(0 to "Write both for two releases."),
            drafts = persistentListOf(0),
            isListed = true,
        ),
        onIntent = {},
    )
}
