package io.thernal.otto.desktop.agent

import io.thernal.otto.core.daemon.AskReply
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.desktop.Outcome
import io.thernal.otto.desktop.desk.DeskOutgoing
import io.thernal.otto.desktop.desk.DeskPointFixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone

/** What the agent's chat asks of the daemon: each command names that agent's session. */
class AgentChatModelTest {
    private val commands = mutableListOf<Pair<String, Map<String, String>>>()
    private val answers = mutableListOf<Pair<String, AskReply>>()
    private val withFiles = mutableListOf<Pair<Map<String, String>, List<String>>>()
    private var history = """{"messages":[{"id":"1","role":"user","text":"go","at":0},""" +
        """{"id":"2","role":"tool","text":"Read 4 files","at":0},{"id":"3","role":"assistant","text":"done","at":0}],"before":"1"}"""
    private var refuse: String? = null
    private val model = AgentChatModel(
        command = { name, args ->
            commands += name to args
            refuse?.let { CommandResult.Failed(it) } ?: CommandResult.Done(if (name == "history") history else "sent")
        },
        answer = { askId, reply ->
            answers += askId to reply
            Outcome.Done
        },
        sendFiles = { args, files ->
            withFiles += args to files.map { it.name }
            CommandResult.Done("sent")
        },
        timeZone = { TimeZone.UTC },
    )
    private val idle = DeskPointFixtures.base
    private val target = mapOf("macId" to "m1", "sessionId" to "d")

    private fun sent() = commands.filterNot { it.first == "history" }

    @Test
    fun `the transcript is the history command's`() = runBlocking {
        model.load(idle)
        assertEquals(listOf("go", "Read 4 files", "done"), model.state.value.lines.map { it.text })
        assertEquals("1", model.state.value.before)
        assertEquals("history" to target, commands.single())
    }

    @Test
    fun `the composer sends to the agent, and its words say direct`() = runBlocking {
        model.send(idle, " go ")
        assertEquals("send" to target + ("text" to "go"), sent().single())
        assertEquals("direct", model.state.value.lines.first().via)
    }

    @Test
    fun `files go with the words as one send, and never as an answer`() = runBlocking {
        val log = DeskOutgoing.Picture("crash.png", byteArrayOf(1))
        model.send(idle, "", listOf(log))
        assertEquals(target + ("text" to "") to listOf("crash.png"), withFiles.single())
        assertTrue(sent().isEmpty())
        assertTrue(model.send(DeskPointFixtures.ask, "Neither", listOf(log)) is Outcome.Failed)
        assertEquals(1, withFiles.size)
        assertTrue(sent().isEmpty())
        assertTrue(model.state.value.notice?.isError == true)
    }

    @Test
    fun `a daemon's via is shown as it says`() = runBlocking {
        history = """{"messages":[{"id":"1","role":"user","text":"go","at":0,"via":"otto"}]}"""
        model.load(idle)
        assertEquals("via Otto", model.state.value.lines.single().via)
    }

    @Test
    fun `words typed where it asks are the answer`() = runBlocking {
        model.send(DeskPointFixtures.ask, "Neither")
        assertEquals("agentAnswer" to target + ("text" to "Neither"), sent().single())
    }

    @Test
    fun `a choice, Esc, stop, clear and close are the daemon's commands`() = runBlocking {
        model.choose(DeskPointFixtures.permission, "Yes")
        model.escape(DeskPointFixtures.screen)
        model.stop(idle)
        model.clear(idle)
        model.close(idle)
        assertEquals(
            listOf(
                "agentAnswer" to target + ("choice" to "Yes"),
                "agentKeys" to target + ("keys" to "Escape"),
                "interrupt" to target,
                "agentClear" to target,
                "agentClose" to target,
            ),
            sent(),
        )
    }

    @Test
    fun `several answers go together with the last`() = runBlocking {
        model.choose(DeskPointFixtures.questions, "dev")
        assertEquals(emptyList(), answers)
        model.send(DeskPointFixtures.questions, "Opus")
        assertEquals(listOf<Pair<String, AskReply>>("q2" to AskReply.Answers(listOf("dev", "Opus"))), answers)
        assertEquals(emptyList(), sent())
    }

    @Test
    fun `a refusal is a notice`() = runBlocking {
        refuse = "the session is working"
        assertEquals(Outcome.Failed("the session is working"), model.send(idle, "go"))
        assertEquals("Not sent — the session is working", model.state.value.notice?.text)
    }

    @Test
    fun `closing its agents too says so, and closing asks the folder's state`() = runBlocking {
        model.close(idle, isClosingChildren = true)
        assertEquals("agentClose" to target + ("children" to "close"), sent().single())
        assertEquals("sent", model.gitStatus(idle))
        assertEquals("gitStatus" to target, sent().last())
    }
}
