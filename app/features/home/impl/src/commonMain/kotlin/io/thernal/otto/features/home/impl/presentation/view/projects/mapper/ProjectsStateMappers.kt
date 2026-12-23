package io.thernal.otto.features.home.impl.presentation.view.projects.mapper

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.home.impl.presentation.mapper.toStateKind
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsState
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectGroup
import io.thernal.otto.features.home.impl.presentation.view.projects.model.ProjectItem
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import kotlinx.collections.immutable.toImmutableList

/**
 * Every computer's agents as projects (the vault hub a repo is in, else the folder's project) and their groups (a
 * computer's folder). A project with anything at work or waiting is open unless the owner folded it, any other folded
 * unless the owner opened it: [flipped] holds the projects the owner turned from that.
 */
internal fun List<LiveSession>.toProjectsState(
    marks: WaitingMarks,
    flipped: Set<String>,
): ProjectsState {
    val projects = filter { session -> session.parentId == null }
        .groupBy { session -> session.shownRepo?.hub ?: session.project }
        .map { (name, sessions) -> sessions.toProject(name = name, marks = marks, flipped = flipped) }
        .sortedWith(
            compareBy({ project -> project.top?.rank() ?: Int.MAX_VALUE }, { project -> project.name.lowercase() }),
        )
    return ProjectsState(isLoaded = true, projects = projects.toImmutableList())
}

/** Where a project stands by what it says: opening or putting off what finished moves no project. */
private fun OtStateKind.rank(): Int {
    return if (this == OtStateKind.Later || this == OtStateKind.Seen) {
        OtStateKind.Done.ordinal
    } else {
        ordinal
    }
}

/** The key the owner's fold of a project is kept under. */
internal fun projectKey(name: String): String {
    return "project:$name"
}

private fun List<LiveSession>.toProject(
    name: String,
    marks: WaitingMarks,
    flipped: Set<String>,
): ProjectItem {
    val groups = groupBy { session -> session.macId to (session.shownRepo?.path ?: session.cwd) }
        .map { (place, sessions) -> sessions.toGroup(macId = place.first, path = place.second, marks = marks) }
        .sortedBy { group -> group.name.lowercase() }
    val top = groups.map { group ->
        group.state
    }.filter { kind -> kind != OtStateKind.Idle }.minByOrNull { kind -> kind.ordinal }
    val isActive = top != null && top.ordinal <= OtStateKind.Pending.ordinal
    return ProjectItem(
        name = name,
        isOpen = isActive != projectKey(name) in flipped,
        top = top,
        groups = groups.toImmutableList(),
    )
}

private fun List<LiveSession>.toGroup(
    macId: String,
    path: String,
    marks: WaitingMarks,
): ProjectGroup {
    val first = minBy { session -> session.toStateKind(marks = marks).ordinal }
    val repoName = first.shownRepo?.name?.substringAfter(delimiter = " · ", missingDelimiterValue = "")
    return ProjectGroup(
        macId = macId,
        path = path,
        name = repoName?.takeIf { it.isNotBlank() } ?: path.trimEnd('/').substringAfterLast('/'),
        state = first.toStateKind(marks = marks),
        line = first.shownLine(),
        sessionId = first.id,
    )
}

/** What a group's row says of its agent: the command it asks to run, what it waits on, else what it last wrote; its first line. */
private fun LiveSession.shownLine(): String {
    val said = point?.command ?: point?.excerpt ?: about ?: lastLine ?: title
    return said.orEmpty().lineSequence().firstOrNull { line -> line.isNotBlank() }?.trim().orEmpty()
}
