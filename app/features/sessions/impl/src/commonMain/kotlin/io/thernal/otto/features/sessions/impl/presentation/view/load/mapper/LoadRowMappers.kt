package io.thernal.otto.features.sessions.impl.presentation.view.load.mapper

import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.features.sessions.api.domain.model.AgentLoadSource
import io.thernal.otto.features.sessions.api.domain.model.MachineLoad
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadQueued
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadReport
import io.thernal.otto.features.sessions.impl.presentation.view.load.model.LoadRowItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/** In the order the computers list them; an agent the phone does not know yet goes by its id. */
internal fun LoadReport.toHolderRows(loads: List<MachineLoad>): ImmutableList<LoadRowItem> {
    return loads.flatMap { load ->
        load.holders.filter { holder -> holder.points > 0 }.map { holder ->
            val session = sessions.firstOrNull { known ->
                known.macId == load.macId && known.id == holder.sessionId
            }
            LoadRowItem(
                key = "${load.macId}/${holder.sessionId}",
                state = session?.state?.toDsState() ?: DsState.Idle,
                name = session?.let { it.name ?: it.title ?: it.project } ?: holder.sessionId,
                repo = session?.let { it.repo?.name ?: it.project }.orEmpty(),
                word = session?.load?.word.orEmpty().replaceFirst(regex = WeightPrefix, replacement = ""),
                points = holder.points,
                isReported = session?.load?.source == AgentLoadSource.Reported,
            )
        }
    }
        .toImmutableList()
}

internal fun List<MachineLoad>.toQueued(): ImmutableList<LoadQueued> {
    return flatMap { load ->
        load.queue.mapIndexed { index, start ->
            LoadQueued(
                key = "${load.macId}/queue/$index",
                name = start.name,
                parentName = start.parentName,
                wait = start.wait,
                startsAt = start.startsAt,
            )
        }
    }
        .toImmutableList()
}

private fun SessionState.toDsState(): DsState {
    return when (this) {
        SessionState.Asks, SessionState.Permission, SessionState.Stuck -> DsState.Needs
        SessionState.Working -> DsState.Working
        SessionState.Pending -> DsState.Pending
        SessionState.Idle -> DsState.Idle
        SessionState.Done -> DsState.Done
        SessionState.Failed -> DsState.Failed
    }
}

/** The daemon starts its word with the weight, which the row already says in points. */
private val WeightPrefix = Regex("^(heavy|normal|light) · ")
