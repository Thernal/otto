package io.thernal.otto.desktop.desk

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.composables.icons.lucide.ArrowLeft
import com.composables.icons.lucide.Lucide
import io.thernal.otto.core.designsystem.components.button.DsButton
import io.thernal.otto.core.designsystem.components.button.DsButtonEmphasis
import io.thernal.otto.core.designsystem.components.button.DsButtonSize
import io.thernal.otto.core.designsystem.components.button.DsIconButton
import io.thernal.otto.core.designsystem.components.button.emphasis.quiet
import io.thernal.otto.core.designsystem.components.button.size.small
import io.thernal.otto.core.designsystem.components.density.DsDensity
import io.thernal.otto.core.designsystem.components.readonlyfoot.DsReadOnlyFoot
import io.thernal.otto.core.designsystem.components.say.DsSay
import io.thernal.otto.core.designsystem.components.say.DsSayCallbacks
import io.thernal.otto.core.designsystem.components.state.DsAgentState
import io.thernal.otto.core.designsystem.components.state.DsStateSaid
import io.thernal.otto.core.designsystem.components.text.DsText
import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.designsystem.foundation.format.day
import io.thernal.otto.core.designsystem.foundation.format.span
import io.thernal.otto.core.designsystem.foundation.theme.DsTheme
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/**
 * A closed chat, read-only: its head, its result on top, the messages from there down, and Reopen at the foot. [onBack]
 * where the rows are not beside it.
 */
@Composable
internal fun DeskClosedPane(
    archive: DeskArchive,
    actions: DeskArchiveActions,
    onReopen: (DeskClosed) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val closed = archive.selected ?: return
    val space = DsTheme.space
    val scope = rememberCoroutineScope()
    val onEarlier: () -> Unit = { scope.launch { actions.onEarlier() } }

    Column(modifier = modifier.fillMaxSize()) {
        Head(closed = closed, onBack = onBack)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(space.space16),
            verticalArrangement = Arrangement.spacedBy(space.space16),
        ) {
            item(key = RESULT_KEY) { Result(closed) }
            val problem = archive.problem
            if (problem != null) {
                item(key = PROBLEM_KEY) {
                    Column(verticalArrangement = Arrangement.spacedBy(space.space8)) {
                        DsText(
                            text = "Could not read the chat — $problem",
                            style = DsTheme.typography.caption,
                            color = DsTheme.colors.danger,
                        )
                        DsButton(onClick = onEarlier, size = DsButtonSize.small) {
                            DsText(text = "Retry")
                        }
                    }
                }
            } else if (!archive.isLoaded) {
                item(key = PROBLEM_KEY) {
                    DsText(
                        text = "Reading the chat…",
                        style = DsTheme.typography.caption,
                        color = DsTheme.colors.content02,
                    )
                }
            }
            if (archive.before != null && problem == null) {
                item(key = EARLIER_KEY) {
                    DsButton(
                        onClick = onEarlier,
                        emphasis = DsButtonEmphasis.quiet,
                        size = DsButtonSize.small,
                        isBusy = archive.isLoading,
                    ) {
                        DsText(text = "Earlier messages")
                    }
                }
            }
            items(archive.lines, key = DeskAgentLine::id) { line ->
                SelectionContainer { DeskAgentLineView(line) }
            }
        }
        DsReadOnlyFoot(text = "Read-only", actionLabel = "Reopen", onAction = { onReopen(closed) })
    }
}

@Composable
private fun Head(
    closed: DeskClosed,
    onBack: (() -> Unit)?,
) {
    val space = DsTheme.space
    val timeZone = TimeZone.currentSystemDefault()
    val at = closed.closedAt?.let(Instant::fromEpochMilliseconds)
    val said = at?.let { "Closed ${day(it, Clock.System.now(), timeZone)} ${clock(it, timeZone)}" } ?: "Closed"
    val facts = listOfNotNull(closed.model?.toModelWord(), closed.repo).joinToString(separator = "") { fact -> " · $fact" }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = space.space16, vertical = space.space8),
        horizontalArrangement = Arrangement.spacedBy(space.space8),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            DsIconButton(
                icon = Lucide.ArrowLeft,
                contentDescription = "Back to the results",
                onClick = onBack,
                emphasis = DsButtonEmphasis.quiet,
                size = DsButtonSize.small,
                density = DsDensity.Desk,
                tooltip = "Back to the results",
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            DsText(text = closed.title, style = DsTheme.typography.heading, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(
                horizontalArrangement = Arrangement.spacedBy(space.space4),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DsStateSaid(state = DsAgentState.Closed, word = said, style = DsTheme.typography.caption)
                DsText(
                    text = facts,
                    style = DsTheme.typography.caption,
                    color = DsTheme.colors.content02,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** What came of it, and under it how that was checked, its branch and how long it took. */
@Composable
private fun Result(closed: DeskClosed) {
    var isOpen by remember(closed.key) { mutableStateOf(true) }
    val details = listOfNotNull(
        closed.checked?.let { "Checked: $it" },
        listOfNotNull(closed.branch, closed.took?.let { span(it.milliseconds) })
            .joinToString(" · ")
            .takeIf { it.isNotEmpty() },
    )

    DsSay(
        title = closed.result ?: closed.title,
        isOpen = isOpen,
        callbacks = DsSayCallbacks(onToggle = { isOpen = !isOpen }),
        state = closed.toDsState(),
        stateDescription = closed.toDsState().name,
        density = DsDensity.Desk,
        description = if (details.isEmpty()) {
            null
        } else {
            { SelectionContainer { DsText(text = details.joinToString("\n")) } }
        },
    )
}

private const val RESULT_KEY = "result"
private const val PROBLEM_KEY = "problem"
private const val EARLIER_KEY = "earlier"
