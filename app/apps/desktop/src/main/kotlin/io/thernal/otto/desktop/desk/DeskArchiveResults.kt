package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import io.thernal.otto.core.designsystem.components.archiverow.DsArchiveEntry
import io.thernal.otto.core.designsystem.components.archiverow.DsArchiveRow
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.field.DsTextField
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.designsystem.foundation.format.day
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone

/** The search field, which takes the keys as the page opens, and the closed chats under the day each closed on. */
@Composable
internal fun DeskArchiveResults(
    archive: DeskArchive,
    actions: DeskArchiveActions,
    onPress: (DeskClosed) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = remember { FocusRequester() }
    val query = rememberUpdatedState(archive.query)
    val now = Clock.System.now()
    val timeZone = TimeZone.currentSystemDefault()
    val days = archive.rows.groupBy { closed ->
        closed.closedAt?.let { day(Instant.fromEpochMilliseconds(it), now, timeZone) }.orEmpty()
    }
    val inset = Modifier.padding(horizontal = DsTheme.space.space16, vertical = DsTheme.space.space8)
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(modifier = modifier.fillMaxSize()) {
        DsTextField(
            text = query,
            onChange = actions.onQuery,
            modifier = inset.focusRequester(focus),
            placeholder = "Search closed chats",
            trailing = if (archive.query.isEmpty()) {
                null
            } else {
                {
                    DsIconButton(
                        icon = Lucide.X,
                        contentDescription = "Clear the search",
                        onClick = { actions.onQuery("") },
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                        density = DsDensity.Desk,
                        tooltip = "Clear the search",
                    )
                }
            },
        )
        val status = archive.status()
        if (status != null) {
            DsText(
                text = status,
                modifier = inset,
                style = DsTheme.typography.caption,
                color = DsTheme.colors.content02,
            )
        }
        if (archive.hasFailed && !archive.isSearching) {
            DsButton(onClick = actions.onRetry, modifier = inset, size = DsButtonSize.small) {
                DsText(text = "Retry")
            }
            return@Column
        }
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
            days.forEach { (label, closed) ->
                item(key = label) {
                    DsSectionHeader(
                        title = label,
                        modifier = Modifier.padding(horizontal = DsTheme.space.space16),
                        meta = closed.size.toString(),
                    )
                }
                items(closed, key = DeskClosed::key) { row ->
                    DsArchiveRow(
                        entry = row.toEntry(archive.computers, timeZone),
                        onPress = { onPress(row) },
                        marks = archive.marks.toImmutableList(),
                        density = DsDensity.Desk,
                        isCurrent = row.key == archive.selected?.key,
                    )
                }
            }
        }
    }
}

/** The line under the field: how the search goes, or that there is nothing to list. */
internal fun DeskArchive.status(): String? = when {
    isSearching -> "Searching…"
    hasFailed -> "Could not search: no computer answered."
    results != null -> listOfNotNull(
        if (results.isEmpty()) "No closed chat holds all these words." else "${results.size} found",
        unsearched.takeIf { it.isNotEmpty() }?.let { "Not searched: $it" },
    ).joinToString("\n")
    listed.isEmpty() -> "No closed chats. They are listed here, with their results."
    else -> null
}

/** A search's row shows what matched in the chat, when its own words do not, in place of the result. */
private fun DeskClosed.toEntry(computers: List<DeskComputer>, timeZone: TimeZone): DsArchiveEntry {
    val computer = computers.firstOrNull { it.id == macId }?.name.takeIf { computers.size > 1 }
    val modelWord = model?.toModelWord()
    return DsArchiveEntry(
        name = title,
        where = listOfNotNull(repo, branch, computer).joinToString(" · "),
        time = closedAt?.let { clock(Instant.fromEpochMilliseconds(it), timeZone) }.orEmpty(),
        state = toDsState(),
        stateDescription = toDsState().name,
        result = hit ?: result,
        model = modelWord?.take(1)?.uppercase(),
        modelDescription = modelWord.orEmpty(),
    )
}

/** How it ended: one closed while it waited was stopped, as nothing of it needs the owner any more. */
internal fun DeskClosed.toDsState(): DsState = when (state) {
    "done" -> DsState.Done
    "failed" -> DsState.Failed
    "idle" -> DsState.Idle
    else -> DsState.Stopped
}
