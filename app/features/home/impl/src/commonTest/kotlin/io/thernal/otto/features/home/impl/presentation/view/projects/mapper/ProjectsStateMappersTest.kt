package io.thernal.otto.features.home.impl.presentation.view.projects.mapper

import io.thernal.otto.core.designsystem.components.ot.OtStateKind
import io.thernal.otto.features.home.impl.HomeFixtures.session
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectsStateMappersTest {
    @Test
    fun `a project's groups are its folders, each with what most needs the owner`() {
        val sessions = listOf(
            session(id = "a", state = SessionState.Working, repo = "app"),
            session(id = "b", state = SessionState.Permission, repo = "app"),
            session(id = "c", state = SessionState.Idle, repo = "web"),
            session(id = "child", state = SessionState.Failed, repo = "app", parentId = "a"),
        )

        val project = sessions.toProjectsState(flipped = emptySet()).projects.single()

        assertEquals("Otto", project.name)
        assertEquals(listOf("app", "web"), project.groups.map { group -> group.name })
        assertEquals(OtStateKind.Perm, project.groups.first().state)
        assertEquals("b", project.groups.first().sessionId)
    }

    @Test
    fun `a project at work is open, a quiet one folded, unless the owner turned it`() {
        val busy = listOf(session(id = "a", state = SessionState.Working))
        val quiet = listOf(session(id = "a", state = SessionState.Idle))

        assertEquals(true, busy.toProjectsState(flipped = emptySet()).projects.single().isOpen)
        assertEquals(false, quiet.toProjectsState(flipped = emptySet()).projects.single().isOpen)
        assertEquals(true, quiet.toProjectsState(flipped = setOf(projectKey("Otto"))).projects.single().isOpen)
    }
}
