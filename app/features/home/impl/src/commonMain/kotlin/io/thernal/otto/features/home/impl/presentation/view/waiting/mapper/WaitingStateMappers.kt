package io.thernal.otto.features.home.impl.presentation.view.waiting.mapper

import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.home.impl.presentation.mapper.agoOf
import io.thernal.otto.features.home.impl.presentation.mapper.toStateKind
import io.thernal.otto.features.home.impl.presentation.model.WaitingAgents
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingAnswer
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingAsk
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingRow
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import kotlin.time.Instant
import kotlinx.collections.immutable.toImmutableList

/** The asks, oldest first, the other agents that need the owner, what finished and what was put off, the latest first. */
internal fun toWaitingState(
    waiting: WaitingAgents,
    sessions: List<LiveSession>,
    marks: WaitingMarks,
    now: Instant,
    sending: List<String>,
): WaitingState {
    val byId = sessions.associateBy { session -> session.macId to session.id }
    val rows = { agents: List<LiveSession> ->
        agents.map { session -> session.toWaitingRow(marks = marks, now = now) }.toImmutableList()
    }
    return WaitingState(
        isLoaded = true,
        asks = waiting.asks
            .map { ask -> ask.toWaitingAsk(session = byId[ask.macId to ask.sessionId]) }
            .toImmutableList(),
        needs = rows(waiting.needs),
        finished = rows(waiting.finished),
        later = rows(waiting.later),
        sending = sending.toImmutableList(),
    )
}

private fun Ask.toWaitingAsk(session: LiveSession?): WaitingAsk {
    val answers = when (kind) {
        AskKind.Permission -> listOf(
            WaitingAnswer(emphasis = OtEmphasis.Secondary, reply = WaitingReply.Permit(isAllowed = false)),
            WaitingAnswer(emphasis = OtEmphasis.Primary, reply = WaitingReply.Permit(isAllowed = true)),
        )

        AskKind.Choice -> options.mapIndexed { index, option ->
            WaitingAnswer(
                emphasis = if (index == options.lastIndex) {
                    OtEmphasis.Primary
                } else {
                    OtEmphasis.Secondary
                },
                reply = WaitingReply.Choose(optionId = option.id, label = option.label),
            )
        }

        AskKind.Text, AskKind.Question -> listOf(
            WaitingAnswer(emphasis = OtEmphasis.Secondary, reply = WaitingReply.Open),
        )
    }
    return WaitingAsk(
        id = id,
        key = "$macId|$sessionId",
        macId = macId,
        sessionId = sessionId,
        kind = if (kind == AskKind.Permission) {
            OtStateKind.Perm
        } else {
            OtStateKind.Ask
        },
        title = session?.name ?: session?.title?.lineSequence()?.firstOrNull()?.trim() ?: title.ifBlank { project },
        where = session?.whereOf() ?: "$project $mac",
        ask = title.takeIf { it.isNotBlank() && session != null } ?: text.lineSequence().firstOrNull().orEmpty(),
        code = session?.point?.command,
        answers = answers.toImmutableList(),
    )
}

private fun LiveSession.toWaitingRow(
    marks: WaitingMarks,
    now: Instant,
): WaitingRow {
    return WaitingRow(
        key = key,
        macId = macId,
        sessionId = id,
        path = shownRepo?.path ?: cwd,
        kind = toStateKind(marks = marks),
        title = name ?: title?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() } ?: whereOf(),
        line = shownLine().ifEmpty { whereOf() },
        ago = agoOf(at = waitsSince, now = now),
        canBeDone = state == SessionState.Done,
    )
}

/** What it waits on, the command it asks to run, else what it last wrote; its first line. */
private fun LiveSession.shownLine(): String {
    val said = about ?: point?.command ?: lastLine
    return said.orEmpty().lineSequence().firstOrNull { line -> line.isNotBlank() }?.trim().orEmpty()
}

/** Where an agent runs, as a card says it: its project and group, `Otto mac`. */
private fun LiveSession.whereOf(): String {
    val group = shownRepo?.name?.substringAfter(
        delimiter = " · ",
        missingDelimiterValue = "",
    )?.takeIf { it.isNotBlank() }
        ?: (shownRepo?.path ?: cwd).trimEnd('/').substringAfterLast('/')
    return "${shownRepo?.hub ?: project} $group"
}
