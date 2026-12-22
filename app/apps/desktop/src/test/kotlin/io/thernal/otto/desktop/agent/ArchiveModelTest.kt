package io.thernal.otto.desktop.agent

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.desktop.desk.DeskClosed
import io.thernal.otto.desktop.desk.DeskComputer
import io.thernal.otto.desktop.desk.status
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone

class ArchiveModelTest {
    private val commands = mutableListOf<Pair<String, Map<String, String>>>()
    private var reply: suspend (name: String, args: Map<String, String>) -> CommandResult = { _, _ ->
        CommandResult.Done("""{"results":[{"sessionId":"s1","name":"Push routes","closed":5,"state":"done","hit":"…deep link…"}]}""")
    }
    private val model = ArchiveModel(
        command = { name, args ->
            commands += name to args
            reply(name, args)
        },
        rest = Duration.ZERO,
        timeZone = { TimeZone.UTC },
    )
    private val here = DeskComputer(id = "m1", name = "Studio", isOnline = true, isThis = true)
    private val off = DeskComputer(id = "m2", name = "Tower", isOnline = false)
    private val old = DeskClosed(macId = "m1", sessionId = "old", closedAt = 1)
    private val new = DeskClosed(macId = "m1", sessionId = "new", closedAt = 2)

    private suspend fun searchFor(words: String) {
        model.update(listOf(old, new), listOf(here, off))
        model.query(words)
        model.search()
    }

    @Test
    fun `without a search the closed chats are listed, the last closed first, and nothing is asked`() = runBlocking {
        searchFor("  ")
        assertEquals(listOf("new", "old"), model.state.value.rows.map { it.sessionId })
        assertNull(model.state.value.status())
        assertTrue(commands.isEmpty())
    }

    @Test
    fun `a search asks the online computers and names those it did not reach`() = runBlocking {
        searchFor(" deep link ")
        assertEquals(listOf("archiveSearch" to mapOf("macId" to "m1", "q" to "deep link")), commands)
        val state = model.state.value
        assertEquals(listOf("m1/s1"), state.rows.map { it.key })
        assertEquals("done", state.rows.single().state)
        assertEquals("…deep link…", state.rows.single().hit)
        assertEquals(listOf("deep", "link"), state.marks)
        assertEquals("1 found\nNot searched: Tower", state.status())
    }

    @Test
    fun `clearing the search lists everything again`() = runBlocking {
        searchFor("deep")
        model.query("")
        assertEquals(listOf("new", "old"), model.state.value.rows.map { it.sessionId })
        assertTrue(model.state.value.marks.isEmpty())
    }

    @Test
    fun `a search replaced while it waits answers nothing`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        reply = { _, _ ->
            gate.await()
            CommandResult.Done("""{"results":[{"sessionId":"stale"}]}""")
        }
        model.update(listOf(old), listOf(here))
        model.query("slow")
        val first = launch(start = CoroutineStart.UNDISPATCHED) { model.search() }
        model.query("slower")
        first.cancelAndJoin()
        gate.complete(Unit)
        assertNull(model.state.value.results)
        assertTrue(model.state.value.isSearching)
    }

    @Test
    fun `a search no computer answers says so and can be tried again`() = runBlocking {
        reply = { _, _ -> CommandResult.Failed("offline") }
        searchFor("deep")
        assertTrue(model.state.value.hasFailed)
        reply = { _, _ -> CommandResult.Done("""{"results":[]}""") }
        model.retry()
        model.search()
        assertEquals(false, model.state.value.hasFailed)
        assertEquals(emptyList(), model.state.value.results)
    }

    @Test
    fun `a closed chat opens on its newest page and reads the earlier ones above it`() = runBlocking {
        reply = { _, args ->
            if (args["before"] == null) {
                CommandResult.Done("""{"messages":[{"id":"a2","role":"assistant","text":"Done.","at":2}],"before":"a2"}""")
            } else {
                CommandResult.Done("""{"messages":[{"id":"u1","role":"user","text":"Go.","at":1}]}""")
            }
        }
        model.open(new)
        assertEquals("archiveOpen" to mapOf("macId" to "m1", "sessionId" to "new"), commands.single())
        assertEquals(listOf("Done."), model.state.value.lines.map { it.text })

        model.loadEarlier()
        assertEquals(mapOf("macId" to "m1", "sessionId" to "new", "before" to "a2"), commands.last().second)
        assertEquals(listOf("Go.", "Done."), model.state.value.lines.map { it.text })
        assertNull(model.state.value.before)
        model.loadEarlier()
        assertEquals(2, commands.size)
    }

    @Test
    fun `a chat that cannot be read says why and is read again`() = runBlocking {
        reply = { _, _ -> CommandResult.Failed("no closed agent new") }
        model.open(new)
        assertEquals("no closed agent new", model.state.value.problem)
        reply = { _, _ -> CommandResult.Done("""{"messages":[]}""") }
        model.loadEarlier()
        assertNull(model.state.value.problem)
        assertTrue(model.state.value.isLoaded)
    }

    @Test
    fun `a late page of a chat that was left changes nothing`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        reply = { _, args ->
            if (args["sessionId"] == "old") {
                gate.await()
            }
            CommandResult.Done("""{"messages":[{"id":"${args["sessionId"]}","role":"assistant","text":"${args["sessionId"]}","at":1}]}""")
        }
        val first = launch(start = CoroutineStart.UNDISPATCHED) { model.open(old) }
        model.open(new)
        gate.complete(Unit)
        first.join()
        assertEquals(listOf("new"), model.state.value.lines.map { it.text })
    }
}
