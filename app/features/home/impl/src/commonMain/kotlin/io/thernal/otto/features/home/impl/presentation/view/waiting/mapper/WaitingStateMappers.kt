package io.thernal.otto.features.home.impl.presentation.view.waiting.mapper

import io.thernal.otto.core.designsystem.components.ot.OtEmphasis
import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.home.impl.presentation.mapper.agoOf
import io.thernal.otto.features.home.impl.presentation.mapper.seenKey
import io.thernal.otto.features.home.impl.presentation.mapper.waitingLooks
import io.thernal.otto.features.home.impl.presentation.view.waiting.contract.WaitingState
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingAnswer
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingAsk
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingLook
import io.thernal.otto.features.home.impl.presentation.view.waiting.model.WaitingReply
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import kotlin.time.Instant
import kotlinx.collections.immutable.toImmutableList

/** The asks, oldest first, then the finished agents that wait for a look, the latest first. */
internal fun toWaitingState(
    asks: List<Ask>,
    sessions: List<LiveSession>,
    seen: Map<String, Long>,
    now: Instant,
    sending: List<String>,
): WaitingState {
    val byId = sessions.associateBy { session -> session.macId to session.id }
    return WaitingState(
        isLoaded = true,
        asks = asks.map { ask -> ask.toWaitingAsk(session = byId[ask.macId to ask.sessionId]) }.toImmutableList(),
        looks = sessions.waitingLooks(seen).map { session -> session.toWaitingLook(now) }.toImmutableList(),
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

private fun LiveSession.toWaitingLook(now: Instant): WaitingLook {
    val at = finishedAt ?: updatedAt
    return WaitingLook(
        key = seenKey(),
        macId = macId,
        sessionId = id,
        path = shownRepo?.path ?: cwd,
        title = name ?: title?.lineSequence()?.firstOrNull()?.trim()?.takeIf { it.isNotBlank() } ?: whereOf(),
        line = lastLine?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim() ?: whereOf(),
        ago = agoOf(at = at, now = now),
        finishedAt = at,
    )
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
