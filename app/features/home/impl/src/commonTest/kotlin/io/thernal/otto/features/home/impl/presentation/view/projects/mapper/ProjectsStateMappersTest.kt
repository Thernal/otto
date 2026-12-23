package io.thernal.otto.features.home.impl.presentation.view.projects.mapper

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.home.impl.HomeFixtures.NOW
import io.thernal.otto.features.home.impl.HomeFixtures.ago
import io.thernal.otto.features.home.impl.HomeFixtures.mac
import io.thernal.otto.features.home.impl.HomeFixtures.session
import io.thernal.otto.features.home.impl.presentation.view.projects.contract.ProjectsState
import io.thernal.otto.features.sessions.api.domain.model.LiveSession
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.domain.model.WaitingMark
import io.thernal.otto.features.sessions.api.domain.model.WaitingMarks
import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectsStateMappersTest {
    private val macs = listOf(
        mac(id = "work", name = "Work"),
        mac(id = "mac", name = "Home", seenAt = 0),
    )

    @Test
    fun `a project has all its repos' agents, and says what most needs the owner`() {
        val sessions = listOf(
            session(id = "a", state = SessionState.Working, repo = "app"),
            session(id = "b", state = SessionState.Permission, repo = "web"),
            session(id = "child", state = SessionState.Failed, repo = "app", parentId = "a"),
        )

        val project = sessions.toState().devices.first { device -> device.id == "mac" }.projects.single()

        assertEquals(Triple("Otto", OtStateKind.Perm, 2), Triple(project.name, project.top, project.terminals))
    }

    @Test
    fun `the same project on two computers is two`() {
        val sessions = listOf(session(id = "a"), session(id = "b").copy(macId = "work"))

        val state = sessions.toState()

        assertEquals(true, state.isHeaded)
        assertEquals(
            listOf("Home" to listOf("mac"), "Work" to listOf("work")),
            state.devices.map { device -> device.name to device.projects.map { project -> project.macId } },
        )
        assertEquals(listOf(false, true), state.devices.map { device -> device.isOnline })
    }

    @Test
    fun `a computer is folded until the owner opens it`() {
        val sessions = listOf(session(id = "a", state = SessionState.Asks))

        val folded = sessions.toState().devices.first { device -> device.id == "mac" }
        val open = sessions.toState(unfolded = setOf(deviceKey("mac"))).devices.first { device -> device.id == "mac" }

        assertEquals(false to OtStateKind.Ask, folded.isOpen to folded.top)
        assertEquals(true, open.isOpen)
    }

    @Test
    fun `a folder the vault does not know is a project with its worktrees`() {
        val plain = session(id = "a").copy(repo = null, cwd = "~/code/tool")
        val sessions = listOf(plain, plain.copy(id = "b", cwd = "~/code/tool.worktrees/agent-1"))

        val project = sessions.toState().devices.first { device -> device.id == "mac" }.projects.single()

        assertEquals(Triple("~/code/tool", "tool", 2), Triple(project.id, project.name, project.terminals))
    }

    @Test
    fun `what finished and was opened is quiet, and its project stays where it stood`() {
        val sessions = listOf(
            session(id = "a", state = SessionState.Done, finishedAt = ago(minutes = 1)),
            session(id = "b", state = SessionState.Idle),
        )
        val marks = WaitingMarks(marks = mapOf(WaitingMark.Read to mapOf("mac|a" to ago(minutes = 1))))

        val project = sessions.toState(marks = marks).devices.first { device -> device.id == "mac" }.projects.single()

        assertEquals(OtStateKind.Seen, project.top)
    }

    @Test
    fun `a project the owner named is called so on its computer alone`() {
        val sessions = listOf(session(id = "a"), session(id = "b").copy(macId = "work"))
        val id = sessions.first().projectId

        val state = sessions.toProjectsState(
            macs = macs,
            marks = WaitingMarks(),
            unfolded = emptySet(),
            now = NOW,
            names = mapOf("mac|$id" to "The app"),
        )

        assertEquals(
            listOf("The app", sessions.first().projectName),
            state.devices.map { device -> device.projects.single().name },
        )
    }

    private fun List<LiveSession>.toState(
        marks: WaitingMarks = WaitingMarks(),
        unfolded: Set<String> = emptySet(),
    ): ProjectsState {
        return toProjectsState(macs = macs, marks = marks, unfolded = unfolded, now = NOW)
    }
}
