package io.thernal.otto.features.sessions.impl.presentation.view.closed.mapper

import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.core.designsystem.foundation.format.day
import io.thernal.otto.core.designsystem.foundation.format.span
import io.thernal.otto.features.sessions.api.domain.model.ArchivedAgent
import io.thernal.otto.features.sessions.impl.presentation.view.archive.mapper.toClosedState
import io.thernal.otto.features.sessions.impl.presentation.view.archive.mapper.toModelWord
import io.thernal.otto.features.sessions.impl.presentation.view.archive.mapper.toTitle
import io.thernal.otto.features.sessions.impl.presentation.view.closed.model.ClosedChatHead
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

internal fun ArchivedAgent.toClosedChatHead(
    now: Instant,
    timeZone: TimeZone,
): ClosedChatHead {
    val at = closedAt?.let { Instant.fromEpochMilliseconds(it) }
    return ClosedChatHead(
        name = toTitle(),
        state = state.toClosedState(),
        closed = at?.let {
            "${day(at = it, now = now, timeZone = timeZone)} ${clock(at = it, timeZone = timeZone)}"
        }.orEmpty(),
        model = model?.toModelWord(),
        repo = repo?.name,
        result = result,
        checked = checked,
        work = listOfNotNull(branch, tookMillis?.let { span(it.milliseconds) }).joinToString(separator = " · "),
    )
}
