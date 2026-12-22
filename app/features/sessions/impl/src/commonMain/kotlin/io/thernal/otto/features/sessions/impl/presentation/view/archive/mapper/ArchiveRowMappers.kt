package io.thernal.otto.features.sessions.impl.presentation.view.archive.mapper

import io.thernal.otto.core.designsystem.components.archiverow.DsArchiveEntry
import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.designsystem.foundation.format.day
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.presentation.view.archive.model.ArchiveDay
import io.thernal.otto.features.sessions.impl.presentation.view.archive.model.ArchiveRowItem
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.TimeZone

/**
 * The chats under the day each closed on, the latest first. [computers] names them by id where there are several, so
 * a row says which one it ran on.
 */
internal fun List<ArchivedAgent>.toArchiveDays(
    computers: Map<String, String>,
    now: Instant,
    timeZone: TimeZone,
): ImmutableList<ArchiveDay> {
    return sortedByDescending { agent -> agent.closedAt ?: 0 }
        .groupBy { agent ->
            agent.closedAt?.let { at -> day(at = Instant.fromEpochMilliseconds(at), now = now, timeZone = timeZone) }
                .orEmpty()
        }
        .map { (label, agents) ->
            ArchiveDay(
                label = label,
                rows = agents.map { agent ->
                    agent.toRow(computer = computers[agent.macId], timeZone = timeZone)
                }.toImmutableList(),
            )
        }
        .toImmutableList()
}

/** A search's row shows what matched in the chat, when its own words do not, in place of the result. */
private fun ArchivedAgent.toRow(
    computer: String?,
    timeZone: TimeZone,
): ArchiveRowItem {
    val modelWord = model?.toModelWord()
    return ArchiveRowItem(
        key = "$macId/$sessionId",
        agent = this,
        entry = DsArchiveEntry(
            name = toTitle(),
            where = listOfNotNull(repo?.name, branch, computer).joinToString(separator = " · "),
            time = closedAt?.let { at -> clock(at = Instant.fromEpochMilliseconds(at), timeZone = timeZone) }.orEmpty(),
            state = state.toClosedState(),
            stateDescription = state.toClosedState().name,
            result = hit ?: result,
            model = modelWord?.take(1)?.uppercase(),
            modelDescription = modelWord.orEmpty(),
        ),
    )
}

internal fun ArchivedAgent.toTitle(): String {
    return name ?: repo?.name ?: sessionId
}

/** How it ended: one closed while it waited was stopped, as nothing of it needs the owner any more. */
internal fun SessionState?.toClosedState(): DsState {
    return when (this) {
        SessionState.Done -> DsState.Done

        SessionState.Failed -> DsState.Failed

        SessionState.Idle -> DsState.Idle

        SessionState.Asks,
        SessionState.Permission,
        SessionState.Stuck,
        SessionState.Working,
        SessionState.Pending,
        null,
        -> DsState.Stopped
    }
}

/** "claude-opus-4-1" and "Opus 5.5" are both Opus; a model this version does not know keeps its own word. */
internal fun String.toModelWord(): String? {
    return KnownModels.firstOrNull { word -> contains(other = word, ignoreCase = true) } ?: takeIf { it.isNotBlank() }
}

private val KnownModels = listOf("Opus", "Sonnet", "Haiku", "Fable")
