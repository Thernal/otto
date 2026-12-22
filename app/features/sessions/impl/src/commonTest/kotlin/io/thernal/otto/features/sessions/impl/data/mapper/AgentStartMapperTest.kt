package io.thernal.otto.features.sessions.impl.data.mapper

import io.thernal.otto.features.sessions.impl.domain.model.AgentStart
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartModel
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPlace
import kotlin.test.Test
import kotlin.test.assertEquals

class AgentStartMapperTest {
    private val start = AgentStart(
        repo = "Otto · app",
        path = null,
        model = AgentStartModel.Opus,
        permissionMode = AgentStartPermissionMode.Default,
        place = AgentStartPlace.Auto,
        branch = "",
        account = null,
        message = "  ",
    )

    @Test
    fun `an untouched start names the repo and the model shown`() {
        assertEquals(mapOf("repo" to "Otto · app", "model" to "opus"), start.toArgs())
    }

    @Test
    fun `a folder that is no hub's repo is named by its path`() {
        assertEquals(mapOf("path" to "~/tmp/x", "model" to "opus"), start.copy(repo = null, path = "~/tmp/x").toArgs())
    }

    @Test
    fun `what was chosen is sent`() {
        val chosen = start.copy(
            model = AgentStartModel.Haiku,
            place = AgentStartPlace.Worktree,
            branch = " feat/notify-landing ",
            account = "work",
            message = " Look at the taps. ",
        )

        assertEquals(
            mapOf(
                "repo" to "Otto · app",
                "model" to "haiku",
                "where" to "worktree",
                "branch" to "feat/notify-landing",
                "account" to "work",
                "message" to "Look at the taps.",
            ),
            chosen.toArgs(),
        )
    }

    @Test
    fun `each permission mode is sent by the computer's word for it the default one not at all`() {
        val sent = AgentStartPermissionMode.entries.map { mode ->
            start.copy(permissionMode = mode).toArgs()["permissionMode"]
        }

        assertEquals(
            listOf(null, "manual", "acceptEdits", "plan", "auto", "dontAsk", "bypassPermissions"),
            sent,
        )
    }

    @Test
    fun `the checkout takes no branch`() {
        assertEquals(
            mapOf("repo" to "Otto · app", "model" to "sonnet", "where" to "checkout"),
            start.copy(model = AgentStartModel.Sonnet, place = AgentStartPlace.Checkout, branch = "x").toArgs(),
        )
    }
}
