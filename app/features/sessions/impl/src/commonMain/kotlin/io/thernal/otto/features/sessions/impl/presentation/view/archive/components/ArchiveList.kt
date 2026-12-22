package io.thernal.otto.features.sessions.impl.presentation.view.archive.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import otto.features.sessions.impl.generated.resources.Res
import otto.features.sessions.impl.generated.resources.archive_empty_text
import otto.features.sessions.impl.generated.resources.archive_empty_title
import otto.features.sessions.impl.generated.resources.archive_failed_text
import otto.features.sessions.impl.generated.resources.archive_failed_title
import otto.features.sessions.impl.generated.resources.archive_found
import otto.features.sessions.impl.generated.resources.archive_none_text
import otto.features.sessions.impl.generated.resources.archive_none_title
import otto.features.sessions.impl.generated.resources.archive_retry
import otto.features.sessions.impl.generated.resources.archive_searching
import otto.features.sessions.impl.generated.resources.archive_unsearched
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.TriangleAlert
import io.thernal.otto.core.designsystem.components.archiverow.DsArchiveRow
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.emptystate.DsEmptyState
import io.thernal.otto.core.designsystem.components.sectionheader.DsSectionHeader
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.components.tone.DsTone
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveCallbacks
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveIntent
import io.thernal.otto.features.sessions.impl.presentation.view.archive.contract.ArchiveState
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The rows by day, under the search's line: how many it found, or which computers it did not reach. */
@Composable
internal fun ArchiveList(
    state: State<ArchiveState>,
    onIntent: (ArchiveIntent) -> Unit,
    callbacks: ArchiveCallbacks,
    modifier: Modifier = Modifier,
) {
    val archive = state.value
    val found = archive.found
    val gutter = Modifier.padding(horizontal = DsTheme.space.gutter, vertical = DsTheme.space.space8)

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = DsTheme.space.space8),
    ) {
        if (archive.isSearching) {
            item(key = STATUS) { Note(text = stringResource(Res.string.archive_searching), modifier = gutter) }
        } else if (found != null && found > 0) {
            item(key = STATUS) {
                Note(text = pluralStringResource(Res.plurals.archive_found, found, found), modifier = gutter)
            }
        }
        if (!archive.isSearching && !archive.hasFailed && archive.unsearched.isNotEmpty()) {
            item(key = UNSEARCHED) {
                Note(text = stringResource(Res.string.archive_unsearched, archive.unsearched), modifier = gutter)
            }
        }
        when {
            archive.isSearching && archive.marks.isEmpty() -> Unit

            archive.hasFailed -> item(key = EMPTY) {
                DsEmptyState(
                    icon = Lucide.TriangleAlert,
                    title = stringResource(Res.string.archive_failed_title),
                    text = stringResource(Res.string.archive_failed_text),
                    modifier = gutter,
                    tone = DsTone.Bad,
                    actions = {
                        DsButton(onClick = { onIntent(ArchiveIntent.Retry) }, size = DsButtonSize.small) {
                            DsText(text = stringResource(Res.string.archive_retry))
                        }
                    },
                )
            }

            found == 0 && !archive.isSearching -> item(key = EMPTY) {
                DsEmptyState(
                    icon = Lucide.Search,
                    title = stringResource(Res.string.archive_none_title),
                    text = stringResource(Res.string.archive_none_text),
                    modifier = gutter,
                )
            }

            archive.isLoaded && archive.query.isBlank() && archive.days.isEmpty() -> item(key = EMPTY) {
                DsEmptyState(
                    icon = Lucide.History,
                    title = stringResource(Res.string.archive_empty_title),
                    text = stringResource(Res.string.archive_empty_text),
                    modifier = gutter,
                )
            }

            else -> archive.days.forEach { day ->
                item(key = day.label) {
                    DsSectionHeader(
                        title = day.label,
                        modifier = Modifier.padding(horizontal = DsTheme.space.gutter),
                        meta = day.rows.size.toString(),
                    )
                }
                items(items = day.rows, key = { row -> row.key }) { row ->
                    DsArchiveRow(
                        entry = row.entry,
                        onPress = { callbacks.onOpen(row.agent) },
                        marks = archive.marks,
                    )
                }
            }
        }
    }
}

@Composable
private fun Note(
    text: String,
    modifier: Modifier,
) {
    DsText(text = text, modifier = modifier, style = DsTheme.typography.caption, color = DsTheme.colors.content02)
}

private const val STATUS = "status"
private const val UNSEARCHED = "unsearched"
private const val EMPTY = "empty"
