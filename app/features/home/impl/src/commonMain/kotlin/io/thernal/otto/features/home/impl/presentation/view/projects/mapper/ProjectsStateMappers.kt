package io.thernal.otto.features.home.impl.presentation.view.projects.mapper

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.home.impl.domain.repository.projectKey
import io.thernal.otto.features.home.impl.presentation.mapper.toStateKind
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsState
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectItem
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectsDevice
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import kotlin.time.Instant
import kotlinx.collections.immutable.toImmutableList

/**
 * Every computer with its projects: a project belongs to the computer it is on, so the same one on two is two. A
 * computer is folded until the owner opens it ([unfolded]); [names] are the projects' own, by their key.
 */
internal fun List<LiveSession>.toProjectsState(
    macs: List<Mac>,
    marks: WaitingMarks,
    unfolded: Set<String>,
    now: Instant,
    names: Map<String, String> = emptyMap(),
): ProjectsState {
    val agents = filter { session -> session.parentId == null }.groupBy { session -> session.macId }
    val devices = macs.map { mac ->
        val projects = agents[mac.id].orEmpty()
            .groupBy { session -> session.projectId }
            .map { (id, sessions) ->
                val project = sessions.toProject(macId = mac.id, id = id, marks = marks)
                project.copy(name = names[projectKey(macId = mac.id, id = id)] ?: project.name)
            }
            .sortedWith(compareBy({ project -> project.top.rank() }, { project -> project.name.lowercase() }))
        ProjectsDevice(
            id = mac.id,
            name = mac.name,
            isOnline = mac.isOnline(now = now),
            isOpen = deviceKey(mac.id) in unfolded,
            top = projects.map { project -> project.top }.filter { kind -> kind != OtStateKind.Idle }.minOrNull(),
            projects = projects.toImmutableList(),
        )
    }
    return ProjectsState(
        isLoaded = true,
        devices = devices.sortedBy { device -> device.name.lowercase() }.toImmutableList(),
    )
}

/** Where a project stands by what it says: opening or putting off what finished moves no project. */
private fun OtStateKind.rank(): Int {
    return if (this == OtStateKind.Later || this == OtStateKind.Seen) {
        OtStateKind.Done.ordinal
    } else {
        ordinal
    }
}

/** The key the owner's fold of a computer is kept under. */
internal fun deviceKey(macId: String): String {
    return "mac:$macId"
}

private fun List<LiveSession>.toProject(
    macId: String,
    id: String,
    marks: WaitingMarks,
): ProjectItem {
    val first = minBy { session -> session.toStateKind(marks = marks).ordinal }
    return ProjectItem(
        macId = macId,
        id = id,
        name = first.projectName,
        folder = first.folder,
        top = first.toStateKind(marks = marks),
        line = first.shownLine(),
        terminals = size,
    )
}

/** What a project's row says of its agent: the command it asks to run, what it waits on, else what it last wrote. */
private fun LiveSession.shownLine(): String {
    val said = point?.command ?: point?.excerpt ?: about ?: lastLine ?: title
    return said.orEmpty().lineSequence().firstOrNull { line -> line.isNotBlank() }?.trim().orEmpty()
}
