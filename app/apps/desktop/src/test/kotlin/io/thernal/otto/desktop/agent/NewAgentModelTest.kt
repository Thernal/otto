package io.thernal.otto.desktop.agent

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.desktop.desk.DeskAgentRef
import io.thernal.otto.desktop.desk.DeskClosed
import io.thernal.otto.desktop.desk.DeskComputer
import io.thernal.otto.desktop.desk.DeskNewNewsKind
import io.thernal.otto.desktop.desk.DeskNewOption
import io.thernal.otto.desktop.desk.DeskPage
import io.thernal.otto.desktop.desk.DeskPermissionMode
import io.thernal.otto.desktop.desk.DeskPlace
import io.thernal.otto.desktop.desk.DeskRepos
import io.thernal.otto.desktop.desk.toNews
import io.thernal.otto.desktop.desk.toReopenPage
import io.thernal.otto.desktop.settings.DeskPreferences
import io.thernal.otto.desktop.settings.MemorySettingsStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class NewAgentModelTest {
    private val commands = mutableListOf<Pair<String, Map<String, String>>>()
    private var hubs = """{"repos":[{"hub":"Otto","name":"mac","path":"~/Otto/mac","present":true,"account":"work"},""" +
        """{"hub":"Otto","name":"app","path":"~/Otto/app","present":true},""" +
        """{"hub":"Recipes","name":"Recipes","path":"~/Recipes","present":false,"remote":"github.com/x/recipes"}]}"""
    private var started: CommandResult = CommandResult.Done("""{"sessionId":"s9"}""")
    private val store = MemorySettingsStore()
    private val model = newModel()
    private val here = DeskComputer(
        id = "m1",
        name = "Studio",
        isOnline = true,
        isThis = true,
        accounts = listOf("personal", "work"),
        workingIn = setOf("~/Otto/app"),
        latestRepo = "/Users/me/Otto/app",
    )
    private val other = DeskComputer(id = "m2", name = "Tower", isOnline = true)

    private fun newModel() = NewAgentModel(DeskPreferences(store)) { name, args ->
        commands += name to args
        if (name == "hubsList") CommandResult.Done(hubs) else started
    }

    private fun sent() = commands.single { it.first == "agentStart" }.second

    private suspend fun choose(option: DeskNewOption, value: String) {
        model.open(option)
        model.choose(model.state.value.choiceValues(option).indexOf(value))
    }

    @Test
    fun `it opens on the latest agent's repo, and the shown model is always sent`() = runBlocking {
        model.show(DeskPage.NewAgent(), listOf(here))
        assertEquals("app", model.state.value.repo?.name)
        assertTrue(model.state.value.isInWorktree)
        model.start()
        assertEquals(mapOf("macId" to "m1", "repo" to "app", "model" to "opus"), sent())
        assertEquals(DeskAgentRef("m1", "s9"), model.state.value.opened)
        assertFalse(model.state.value.canStart)
    }

    @Test
    fun `the words written stay when the new chat is opened again from another folder, and go with the start`() = runBlocking {
        model.show(DeskPage.NewAgent(), listOf(here))
        model.draft("Fix the folders")
        model.show(DeskPage.NewAgent("m1", "~/Otto/mac"), listOf(here))
        assertEquals("Fix the folders", model.state.value.draft)
        assertEquals("mac", model.state.value.repo?.name)

        model.start()
        assertEquals("Fix the folders", sent()["message"])
        assertEquals("", model.state.value.draft)
    }

    @Test
    fun `a folder's page opens on its repo`() = runBlocking {
        model.show(DeskPage.NewAgent("m1", "~/Otto/mac"), listOf(here))
        assertEquals("mac", model.state.value.repo?.name)
        assertEquals("work", model.state.value.repo?.account)
    }

    @Test
    fun `a reopened agent starts in a worktree on its branch, with its model`() = runBlocking {
        val closed = DeskClosed(
            macId = "m1",
            sessionId = "s1",
            path = "~/Otto/mac",
            branch = "feat/x",
            model = "Sonnet 5.5",
        )
        model.show(closed.toReopenPage(), listOf(here))
        model.start()
        assertEquals(
            mapOf("macId" to "m1", "repo" to "mac", "model" to "sonnet", "where" to "worktree", "branch" to "feat/x"),
            sent(),
        )
    }

    @Test
    fun `an agent of the main branch reopens without one`() {
        val closed = DeskClosed(macId = "m1", sessionId = "s1", path = "~/Otto/mac", branch = "main")
        assertNull(closed.toReopenPage().branch)
    }

    @Test
    fun `a folder that no hub names is sent as its path`() = runBlocking {
        model.show(DeskPage.NewAgent("m1", "~/Elsewhere"), listOf(here))
        model.start()
        assertEquals(mapOf("macId" to "m1", "path" to "~/Elsewhere", "model" to "opus"), sent())
    }

    @Test
    fun `what was chosen goes with it`() = runBlocking {
        model.show(DeskPage.NewAgent(), listOf(here))
        choose(DeskNewOption.Model, "Sonnet")
        choose(DeskNewOption.Account, "work")
        model.branch(" feat/x ")
        model.draft(" go ")
        model.start()
        assertEquals(
            mapOf(
                "macId" to "m1", "repo" to "app", "model" to "sonnet", "where" to "worktree",
                "branch" to "feat/x", "account" to "work", "message" to "go",
            ),
            sent(),
        )
    }

    @Test
    fun `each permission mode is sent by the computer's word for it, the default one not at all`() {
        assertEquals(
            listOf(null, "manual", "acceptEdits", "plan", "auto", "dontAsk", "bypassPermissions"),
            DeskPermissionMode.entries.map { it.arg },
        )
    }

    @Test
    fun `the permission mode chosen goes with the start and is there after a restart`() = runBlocking {
        model.show(DeskPage.NewAgent(), listOf(here))
        assertEquals(DeskPermissionMode.Default, model.state.value.permissionMode)
        choose(DeskNewOption.Permission, "AcceptEdits")
        model.reset()
        model.show(DeskPage.NewAgent(), listOf(here))
        assertEquals(DeskPermissionMode.AcceptEdits, model.state.value.permissionMode)
        val restarted = newModel()
        restarted.show(DeskPage.NewAgent(), listOf(here))
        restarted.start()
        assertEquals("acceptEdits", sent()["permissionMode"])
    }

    @Test
    fun `the checkout takes no branch, and another repo forgets branch and account`() = runBlocking {
        model.show(DeskPage.NewAgent(), listOf(here))
        choose(DeskNewOption.Account, "work")
        model.branch("feat/x")
        choose(DeskNewOption.Repo, "~/Otto/mac")
        assertEquals("", model.state.value.branch)
        assertNull(model.state.value.account)
        assertEquals(DeskPlace.Auto, model.state.value.place)
        model.branch("feat/y")
        choose(DeskNewOption.Branch, "Checkout")
        model.start()
        assertEquals(mapOf("macId" to "m1", "repo" to "mac", "model" to "opus", "where" to "checkout"), sent())
    }

    @Test
    fun `a slash draft names options and is no message`() = runBlocking {
        model.show(DeskPage.NewAgent(), listOf(here))
        model.draft("/mo")
        assertEquals(listOf(DeskNewOption.Model), model.state.value.slashOptions)
        model.start()
        assertFalse("message" in sent())
        model.reset()
        model.show(DeskPage.NewAgent(), listOf(here))
        model.draft("/")
        model.open(DeskNewOption.Model)
        assertEquals("", model.state.value.draft)
    }

    @Test
    fun `another computer is asked for its own repos, and a start passed to it says so`() = runBlocking {
        model.show(DeskPage.NewAgent(), listOf(here, other))
        choose(DeskNewOption.Computer, "m2")
        assertEquals("hubsList" to mapOf("macId" to "m2"), commands.last())
        choose(DeskNewOption.Repo, "~/Recipes")
        started = CommandResult.Done("{}")
        model.start()
        assertEquals(mapOf("macId" to "m2", "repo" to "Recipes", "model" to "opus"), sent())
        assertTrue(model.state.value.isSent)
    }

    @Test
    fun `a repo that is not there is cloned first`() = runBlocking {
        model.show(DeskPage.NewAgent("m1", "~/Recipes"), listOf(here))
        assertEquals(DeskNewNewsKind.Clone, model.state.value.toNews().single().kind)
        started = CommandResult.Done("""{"cloning":true}""")
        model.start()
        assertTrue(model.state.value.isCloning)
        assertFalse(model.state.value.canStart)
        assertEquals("Cloning Recipes", model.state.value.toNews().single().title)
    }

    @Test
    fun `a refused start keeps the words and says why`() = runBlocking {
        model.show(DeskPage.NewAgent(), listOf(here))
        model.draft("go")
        started = CommandResult.Failed("no repo app")
        model.start()
        assertEquals("go", model.state.value.draft)
        assertEquals("Not started — no repo app", model.state.value.notice?.text)
        assertTrue(model.state.value.canStart)
    }

    @Test
    fun `an unread list is read again on try again, and an offline computer is not asked`() = runBlocking {
        hubs = "nonsense"
        model.show(DeskPage.NewAgent(), listOf(here))
        assertTrue(model.state.value.repos is DeskRepos.Failed)
        assertFalse(model.state.value.canStart)
        hubs = """{"repos":[]}"""
        model.retry()
        assertTrue(model.state.value.repos is DeskRepos.Loaded)
        commands.clear()
        model.reset()
        model.show(DeskPage.NewAgent(), listOf(here.copy(isOnline = false)))
        assertTrue(commands.isEmpty())
        assertEquals("Studio is offline", model.state.value.toNews().single().title)
    }

    @Test
    fun `a full budget is said and does not stop the owner's start`() = runBlocking {
        model.show(DeskPage.NewAgent(), listOf(here.copy(used = 9, budget = 8)))
        assertEquals("Load 9 of 8 — yours starts anyway", model.state.value.toNews().single().title)
        assertTrue(model.state.value.canStart)
    }
}
