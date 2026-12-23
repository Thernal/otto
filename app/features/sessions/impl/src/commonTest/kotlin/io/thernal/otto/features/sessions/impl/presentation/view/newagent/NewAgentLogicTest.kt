package io.thernal.otto.features.sessions.impl.presentation.view.newagent

import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.matches
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.storage.testing.FakeKeyValueStore
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.sessions.api.domain.model.AgentHub
import io.thernal.otto.features.sessions.api.domain.model.Mac
import io.thernal.otto.features.sessions.impl.data.repository.DraftRepositoryImpl
import io.thernal.otto.features.sessions.impl.data.repository.PermissionModeRepositoryImpl
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolder
import io.thernal.otto.features.sessions.impl.domain.model.AgentFolders
import io.thernal.otto.features.sessions.impl.domain.model.AgentStart
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartModel
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPermissionMode
import io.thernal.otto.features.sessions.impl.domain.model.AgentStartPlace
import io.thernal.otto.features.sessions.impl.domain.model.StartedAgent
import io.thernal.otto.features.sessions.impl.domain.repository.SessionRepository
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentEffect
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.contract.NewAgentState
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.folder.contract.NewAgentFoldersIntent
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentOption
import io.thernal.otto.features.sessions.impl.presentation.view.newagent.model.NewAgentRepos
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class NewAgentLogicTest {
    private val keyValueStore = FakeKeyValueStore()
    private val draftRepository = DraftRepositoryImpl()
    private val sessionRepository = mock<SessionRepository> {
        every { sessions() } returns flowOf(emptyList())
        every { loads() } returns flowOf(emptyList())
        every { macs() } returns flowOf(listOf(mac("off", seenAt = 0), mac("on", seenAt = NOW)))
        everySuspend { hubs(any()) } returns listOf(APP, RECIPES)
        everySuspend { startAgent(any(), any()) } returns StartedAgent(sessionId = "s1", isCloning = false)
    }

    @Test
    fun `it opens on the first online computer with its first repo`() = runTest {
        storeTest(NewAgentState(), logic()) {
            subscribe()
            skipAll()

            assertEquals("on", state.macId)
            assertEquals(APP, state.repo)
            assertTrue(state.canStart)
        }
        verifySuspend(VerifyMode.exactly(1)) { sessionRepository.hubs("on") }
    }

    @Test
    fun `the folder named opens as its repo or by its path when no hub has it`() = runTest {
        storeTest(NewAgentState(macId = "on", path = RECIPES.path), logic(path = RECIPES.path)) {
            subscribe()
            skipAll()
            assertEquals(RECIPES, state.repo)
        }
        storeTest(NewAgentState(macId = "on", path = "~/tmp/x"), logic(path = "~/tmp/x")) {
            subscribe()
            skipAll()
            assertEquals(null, state.repo)
            assertTrue(state.canStart)
        }
    }

    @Test
    fun `a message typed and left is there in the next new agent's chat until an agent starts with it`() = runTest {
        storeTest(NewAgentState(), logic()) {
            subscribe()
            skipAll()
            send(NewAgentIntent.Draft(text = "Fix the folders"))
            skipAll()
        }
        storeTest(NewAgentState(macId = "on", path = RECIPES.path), logic(path = RECIPES.path)) {
            subscribe()
            skipAll()
            assertEquals("Fix the folders", state.draft)

            send(NewAgentIntent.Start)
            skipAll()
            send(NewAgentIntent.Confirmed)
            skipAll()
        }
        storeTest(NewAgentState(), logic()) {
            subscribe()
            skipAll()
            assertEquals("", state.draft)
        }
    }

    @Test
    fun `starting checks the owner first then opens the agent`() = runTest {
        storeTest(NewAgentState(), logic()) {
            subscribe()
            skipAll()
            send(NewAgentIntent.Start)
            expectEffect(NewAgentEffect.Check(computer = "on"))
            verifySuspend(VerifyMode.exactly(0)) { sessionRepository.startAgent(any(), any()) }

            send(NewAgentIntent.Confirmed)
            skip()
            expectEffect(NewAgentEffect.Opened(macId = "on", sessionId = "s1"))
            skipAll()
        }
    }

    @Test
    fun `the options chosen and the first message go with the start`() = runTest {
        storeTest(NewAgentState(), logic()) {
            subscribe()
            skipAll()
            send(NewAgentIntent.Draft("Go"), NewAgentIntent.Open(NewAgentOption.Model))
            skipAll()
            assertEquals("Go", state.draft)
            send(NewAgentIntent.Choose(1), NewAgentIntent.Branch("feat/x"), NewAgentIntent.Draft("Go."))
            send(NewAgentIntent.Confirmed)
            skip()
            skipAll()
        }
        verifySuspend(VerifyMode.exactly(1)) {
            sessionRepository.startAgent(
                "on",
                AgentStart(
                    repo = APP.name,
                    path = null,
                    model = AgentStartModel.Sonnet,
                    permissionMode = AgentStartPermissionMode.Default,
                    place = AgentStartPlace.Worktree,
                    branch = "feat/x",
                    account = null,
                    message = "Go.",
                ),
            )
        }
    }

    @Test
    fun `a new project is made in the folder looked up`() = runTest {
        everySuspend { sessionRepository.folders(macId = "on", path = null) } returns HOME
        everySuspend { sessionRepository.folders(macId = "on", path = "~/code") } returns CODE
        storeTest(NewAgentState(), logic()) {
            subscribe()
            send(NewAgentIntent.Browse)
            skipAll()
            assertEquals(HOME, state.folders.folders)

            send(NewAgentIntent.Folders(NewAgentFoldersIntent.Enter(name = "code")))
            send(NewAgentIntent.Folders(NewAgentFoldersIntent.Name(text = "../x")))
            skipAll()
            assertEquals(false, state.folders.canCreate)
            send(NewAgentIntent.Folders(NewAgentFoldersIntent.Name(text = " atlas ")))
            send(NewAgentIntent.Folders(NewAgentFoldersIntent.Create))
            skipAll()
            assertEquals(false, state.folders.isOpen)
            assertEquals("~/code/atlas", state.path)

            send(NewAgentIntent.Confirmed)
            skipAll()
        }
        verifySuspend(VerifyMode.exactly(1)) {
            sessionRepository.startAgent(
                macId = "on",
                start = matches { start -> start.isNew && start.path == "~/code/atlas" && start.repo == null },
            )
        }
    }

    @Test
    fun `a folder that is a hub's repo is that repo and one not read says why`() = runTest {
        everySuspend {
            sessionRepository.folders(
                macId = "on",
                path = null,
            )
        } throws Failure(message = "No such command")
        storeTest(NewAgentState(), logic()) {
            subscribe()
            send(NewAgentIntent.Browse)
            skipAll()
            assertEquals("No such command".ui(), state.folders.reason)

            everySuspend { sessionRepository.folders(macId = "on", path = null) } returns HOME.copy(path = RECIPES.path)
            send(NewAgentIntent.Folders(NewAgentFoldersIntent.Retry))
            send(NewAgentIntent.Folders(NewAgentFoldersIntent.Choose))
            skipAll()
            assertEquals(RECIPES, state.repo)
            assertEquals(null, state.path)
        }
    }

    @Test
    fun `a repo to be cloned stays on the screen and cannot start twice`() = runTest {
        everySuspend { sessionRepository.startAgent(any(), any()) } returns
            StartedAgent(sessionId = null, isCloning = true)
        storeTest(NewAgentState(), logic()) {
            subscribe()
            skipAll()
            send(NewAgentIntent.Confirmed)
            skipAll()

            assertTrue(state.isCloning)
            assertFalse(state.canStart)
        }
    }

    @Test
    fun `repos not read say why`() = runTest {
        everySuspend { sessionRepository.hubs(any()) } throws Failure(message = "offline")
        storeTest(NewAgentState(), logic()) {
            subscribe()
            skipAll()
            assertTrue(state.repos is NewAgentRepos.Failed)
            assertFalse(state.canStart)
        }
    }

    @Test
    fun `a reopened agent keeps its branch on the computer it ran on not on another`() = runTest {
        val reopened = NewAgentState(path = APP.path, branch = "feat/x", place = AgentStartPlace.Worktree)
        storeTest(reopened, logic(path = APP.path)) {
            subscribe()
            skipAll()
            assertEquals("feat/x", state.branch)
            assertEquals(AgentStartPlace.Worktree, state.place)

            send(NewAgentIntent.Open(NewAgentOption.Computer), NewAgentIntent.Choose(0))
            skipAll()
            assertEquals("", state.branch)
            assertEquals(AgentStartPlace.Auto, state.place)
        }
    }

    @Test
    fun `the permission mode chosen is there the next time and goes with the start`() = runTest {
        storeTest(NewAgentState(), logic()) {
            subscribe()
            skipAll()
            assertEquals(AgentStartPermissionMode.Default, state.permissionMode)
            send(NewAgentIntent.Open(NewAgentOption.Permission))
            send(NewAgentIntent.Choose(AgentStartPermissionMode.Plan.ordinal))
            skipAll()
            assertEquals(AgentStartPermissionMode.Plan, state.permissionMode)
        }
        storeTest(NewAgentState(), logic()) {
            subscribe()
            skipAll()
            assertEquals(AgentStartPermissionMode.Plan, state.permissionMode)
            send(NewAgentIntent.Confirmed)
            skip()
            skipAll()
        }
        verifySuspend(VerifyMode.exactly(1)) {
            sessionRepository.startAgent(
                "on",
                AgentStart(
                    repo = APP.name,
                    path = null,
                    model = AgentStartModel.Opus,
                    permissionMode = AgentStartPermissionMode.Plan,
                    place = AgentStartPlace.Auto,
                    branch = "",
                    account = null,
                    message = "",
                ),
            )
        }
    }

    private fun logic(path: String? = null): NewAgentLogic {
        return NewAgentLogic(
            path = path,
            sessionRepository = sessionRepository,
            permissionModeRepository = PermissionModeRepositoryImpl(keyValueStore = keyValueStore),
            draftRepository = draftRepository,
            clock = object : Clock {
                override fun now(): Instant {
                    return Instant.fromEpochMilliseconds(NOW)
                }
            },
        )
    }
}

private fun mac(
    id: String,
    seenAt: Long,
): Mac {
    return Mac(id = id, name = id, aliases = mapOf("personal" to "a1"), lastSeenAt = seenAt)
}

private const val NOW = 1_793_000_000_000L

private val APP = AgentHub(
    hub = "Otto",
    name = "Otto · app",
    path = "~/Desktop/Projects/Otto/app",
    remote = null,
    isPresent = true,
    account = "personal",
)
private val RECIPES = APP.copy(
    hub = "Recipes",
    name = "Recipes",
    path = "~/Desktop/Projects/Recipes",
    isPresent = false,
)

private val HOME = AgentFolders(
    path = "~",
    parent = null,
    folders = listOf(AgentFolder(name = "code", isRepo = false)),
    isCut = false,
)
private val CODE = AgentFolders(path = "~/code", parent = "~", folders = emptyList(), isCut = false)
