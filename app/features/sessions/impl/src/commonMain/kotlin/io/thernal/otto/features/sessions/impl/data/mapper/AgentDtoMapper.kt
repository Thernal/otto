package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.core.protocol.AgentLoadDto
import io.thernal.otto.core.protocol.AgentRepoDto
import io.thernal.otto.core.protocol.LiveState
import io.thernal.otto.core.protocol.PointChoiceDto
import io.thernal.otto.core.protocol.PointDto
import io.thernal.otto.features.sessions.api.domain.model.AgentChoice
import io.thernal.otto.features.sessions.api.domain.model.AgentLoad
import io.thernal.otto.features.sessions.api.domain.model.AgentLoadSource
import io.thernal.otto.features.sessions.api.domain.model.AgentOrigin
import io.thernal.otto.features.sessions.api.domain.model.AgentPoint
import io.thernal.otto.features.sessions.api.domain.model.AgentPointKind
import io.thernal.otto.features.sessions.api.domain.model.AgentRepo
import io.thernal.otto.features.sessions.api.domain.model.SessionState

/** `waiting`, from a daemon older than the manager's states, reads as [SessionState.Asks]. */
internal fun LiveState.toSessionState(): SessionState {
    return when (this) {
        LiveState.Working -> SessionState.Working
        LiveState.Waiting, LiveState.Asks -> SessionState.Asks
        LiveState.Permission -> SessionState.Permission
        LiveState.Stuck -> SessionState.Stuck
        LiveState.Idle -> SessionState.Idle
        LiveState.Done -> SessionState.Done
        LiveState.Failed -> SessionState.Failed
    }
}

internal fun AgentRepoDto.toAgentRepo(): AgentRepo {
    return AgentRepo(hub = hub, name = name, path = path)
}

/** `null` for an origin this version does not know. */
internal fun String.toAgentOrigin(): AgentOrigin? {
    return when (this) {
        "otto" -> AgentOrigin.Otto
        "app" -> AgentOrigin.App
        "terminal" -> AgentOrigin.Terminal
        else -> null
    }
}

/** `null` for a point of a kind this version does not know: there is nothing it could draw. */
internal fun PointDto.toAgentPoint(): AgentPoint? {
    val pointKind = when (kind) {
        "ask" -> AgentPointKind.Ask
        "permission" -> AgentPointKind.Permission
        "screen" -> AgentPointKind.Screen
        "failure" -> AgentPointKind.Failure
        else -> return null
    }
    return AgentPoint(
        kind = pointKind,
        askId = askId,
        command = command,
        excerpt = excerpt,
        choices = choices.map { choice -> choice.toAgentChoice() },
        escKeys = escKeys,
    )
}

private fun PointChoiceDto.toAgentChoice(): AgentChoice {
    return AgentChoice(label = label, sub = sub, isPick = isPick, keys = keys)
}

/** A source other than `reported` is a guess: [AgentLoadSource.Estimated]. */
internal fun AgentLoadDto.toAgentLoad(): AgentLoad {
    val source = if (src == "reported") {
        AgentLoadSource.Reported
    } else {
        AgentLoadSource.Estimated
    }
    return AgentLoad(points = points, word = word, source = source, at = at)
}
