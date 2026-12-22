package io.thernal.otto.desktop.agent

import io.thernal.otto.core.daemon.AskReply
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.designsystem.foundation.format.clock
import io.thernal.otto.desktop.Outcome
import io.thernal.otto.desktop.desk.DeskAgentChat
import io.thernal.otto.desktop.desk.DeskAgentItem
import io.thernal.otto.desktop.desk.DeskNotice
import io.thernal.otto.desktop.desk.DeskOutgoing
import io.thernal.otto.desktop.desk.DeskRetry
import io.thernal.otto.desktop.desk.deskPointOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json

/**
 * The chat of the agent that is open: its transcript, read through the daemon's `history`, and every press on it, sent
 * as the commands the phone's use, each naming that agent's session. [answer] answers an ask of several questions;
 * [sendFiles] sends a message with files (`send` with what the daemon keeps of them).
 */
class AgentChatModel(
    private val command: suspend (name: String, args: Map<String, String>) -> CommandResult,
    private val answer: suspend (askId: String, reply: AskReply) -> Outcome,
    private val sendFiles: suspend (args: Map<String, String>, files: List<DeskOutgoing>) -> CommandResult =
        { _, _ -> CommandResult.Failed("files cannot be sent from here") },
    private val timeZone: () -> TimeZone = TimeZone::currentSystemDefault,
) {
    private val mutable = MutableStateFlow(DeskAgentChat())
    private val json = Json { ignoreUnknownKeys = true }

    /** The words sent from here, by session: the transcript does not say how they came. */
    private val direct = mutableMapOf<String, MutableSet<String>>()

    /** The current state. */
    val state: StateFlow<DeskAgentChat> = mutable.asStateFlow()

    /** Reads [agent]'s newest messages: when it is opened, and again each time it changes. */
    suspend fun load(agent: DeskAgentItem) {
        mutable.update { if (it.ref == agent.ref) it else DeskAgentChat(ref = agent.ref) }
        val result = run(agent, "history")
        val page = (result as? CommandResult.Done)?.let { read(it.message) }
        update(agent) { chat ->
            if (page == null) {
                val reason = (result as? CommandResult.Failed)?.reason?.ifBlank { null } ?: "no transcript came"
                chat.copy(problem = reason.takeIf { !chat.isLoaded })
            } else {
                val newest = lines(agent, page)
                val first = newest.firstOrNull()?.id
                // Older pages already read stay while the newest page still joins them.
                val kept = chat.lines.takeWhile { it.id != first }
                val isJoined = first != null && kept.size < chat.lines.size
                chat.copy(
                    lines = if (isJoined) kept + newest else newest,
                    before = if (isJoined) chat.before else page.before,
                    isLoaded = true,
                    problem = null,
                )
            }
        }
    }

    /** Reads the page older than the oldest shown. */
    suspend fun loadEarlier(agent: DeskAgentItem) {
        val chat = state.value
        val before = chat.before
        if (chat.ref != agent.ref || before == null || chat.isLoadingEarlier) {
            return
        }
        update(agent) { it.copy(isLoadingEarlier = true) }
        val result = run(agent, "history", "before" to before)
        val page = (result as? CommandResult.Done)?.let { read(it.message) }
        update(agent) {
            if (page == null) {
                it.copy(isLoadingEarlier = false, notice = failed("Could not read the earlier messages", result))
            } else {
                val known = it.lines.map { line -> line.id }.toSet()
                it.copy(
                    lines = lines(agent, page).filterNot { line -> line.id in known } + it.lines,
                    before = page.before,
                    isLoadingEarlier = false,
                )
            }
        }
    }

    /**
     * The owner's words, to [agent] alone, with [files] put on them. Where it asks, or stands at a screen that takes
     * words, they are the answer, and files are refused; else they are a message, files and all.
     */
    suspend fun send(agent: DeskAgentItem, text: String, files: List<DeskOutgoing> = emptyList()): Outcome {
        val words = text.trim()
        if (words.isEmpty() && files.isEmpty()) {
            return Outcome.Failed("nothing to send")
        }
        mutable.update { if (it.ref == agent.ref) it else DeskAgentChat(ref = agent.ref) }
        if (state.value.isSending) {
            return Outcome.Failed("the last message is still being sent")
        }
        val point = agent.point
        if (point?.kind == "ask" && agent.ask?.questions.orEmpty().size > 1) {
            return answerOne(agent, words)
        }
        val isAnswer = point?.kind == "ask" || point?.kind == "screen" && point.choices.isEmpty()
        if (isAnswer && files.isNotEmpty()) {
            val notice = DeskNotice("Not sent — it waits for an answer in words; send the files once it has one", isError = true)
            update(agent) { it.copy(notice = notice) }
            return Outcome.Failed("an answer takes no files")
        }
        update(agent) { it.copy(isSending = true, notice = null) }
        val result = when {
            isAnswer -> run(agent, "agentAnswer", "text" to words)
            files.isEmpty() -> run(agent, "send", "text" to words)
            else -> sendFiles(mapOf("macId" to agent.ref.macId, "sessionId" to agent.ref.sessionId, "text" to words), files)
        }
        if (result is CommandResult.Done) {
            direct.getOrPut(agent.ref.sessionId) { mutableSetOf() }.add(words)
        }
        update(agent) {
            it.copy(isSending = false, notice = (result as? CommandResult.Failed)?.let { _ -> failed("Not sent", result) })
        }
        if (result is CommandResult.Done) {
            load(agent)
        }
        return result.toOutcome()
    }

    /** One of the choices at [agent]'s point. */
    suspend fun choose(agent: DeskAgentItem, label: String): Outcome =
        if (agent.point?.kind == "ask" && agent.ask?.questions.orEmpty().size > 1) {
            answerOne(agent, label)
        } else {
            act(agent, "Not answered", "agentAnswer", "choice" to label)
        }

    /** Esc at a stuck screen. */
    suspend fun escape(agent: DeskAgentItem): Outcome {
        val keys = agent.point?.escKeys.orEmpty()
        if (keys.isEmpty()) {
            return Outcome.Done
        }
        return act(agent, "Esc was not sent", "agentKeys", "keys" to keys.joinToString(" "))
    }

    /** Stops the turn. */
    suspend fun stop(agent: DeskAgentItem): Outcome {
        mutable.update { if (it.ref == agent.ref) it else DeskAgentChat(ref = agent.ref) }
        if (state.value.isStopping) {
            return Outcome.Failed("it is being stopped")
        }
        update(agent) { it.copy(isStopping = true, notice = null) }
        val result = run(agent, "interrupt")
        update(agent) {
            it.copy(isStopping = false, notice = (result as? CommandResult.Failed)?.let { _ -> failed("Not stopped", result) })
        }
        return result.toOutcome()
    }

    suspend fun clear(agent: DeskAgentItem): Outcome = act(agent, "Not cleared", "agentClear")

    /** Closes [agent]; the agents it started keep running unless [isClosingChildren]. */
    suspend fun close(agent: DeskAgentItem, isClosingChildren: Boolean = false): Outcome =
        if (isClosingChildren) {
            act(agent, "Not closed", "agentClose", "children" to "close")
        } else {
            // Keeping them is what the computer does unless told otherwise.
            act(agent, "Not closed", "agentClose")
        }

    /** What [agent]'s folder holds now, in its computer's words; `null` when it is not read. */
    suspend fun gitStatus(agent: DeskAgentItem): String? =
        (run(agent, "gitStatus") as? CommandResult.Done)?.message?.takeIf { it.isNotBlank() }

    fun dismissNotice() {
        mutable.update { it.copy(notice = null) }
    }

    /** Keeps an answer to one of several questions; the last one sends them all. */
    private suspend fun answerOne(agent: DeskAgentItem, words: String): Outcome {
        val askId = agent.point?.askId ?: return Outcome.Failed("no ask of it is open")
        mutable.update { if (it.ref == agent.ref) it else DeskAgentChat(ref = agent.ref) }
        val answers = state.value.answers + words
        val count = agent.ask?.questions.orEmpty().size
        if (answers.size < count) {
            update(agent) { it.copy(answers = answers, notice = null) }
            return Outcome.Done
        }
        update(agent) { it.copy(isActing = true, notice = null) }
        val outcome = answer(askId, AskReply.Answers(answers.take(count)))
        update(agent) {
            it.copy(
                isActing = false,
                answers = if (outcome is Outcome.Done) emptyList() else it.answers,
                notice = (outcome as? Outcome.Failed)?.let { problem ->
                    DeskNotice("Not answered — ${problem.reason}", isError = true, retry = DeskRetry.None)
                },
            )
        }
        return outcome
    }

    private suspend fun act(agent: DeskAgentItem, failure: String, name: String, vararg args: Pair<String, String>): Outcome {
        mutable.update { if (it.ref == agent.ref) it else DeskAgentChat(ref = agent.ref) }
        if (state.value.isActing) {
            return Outcome.Failed("the last action is still running")
        }
        update(agent) { it.copy(isActing = true, notice = null) }
        val result = run(agent, name, *args)
        update(agent) {
            it.copy(isActing = false, notice = (result as? CommandResult.Failed)?.let { _ -> failed(failure, result) })
        }
        return result.toOutcome()
    }

    private suspend fun run(agent: DeskAgentItem, name: String, vararg args: Pair<String, String>): CommandResult =
        command(name, mapOf("macId" to agent.ref.macId, "sessionId" to agent.ref.sessionId) + args)

    /** Changes the state while it is still [agent]'s: a late reply of another agent's changes nothing. */
    private fun update(agent: DeskAgentItem, change: (DeskAgentChat) -> DeskAgentChat) {
        mutable.update { if (it.ref == agent.ref) change(it) else it }
    }

    private fun read(output: String): AgentHistoryDto? =
        runCatching { json.decodeFromString(AgentHistoryDto.serializer(), output) }.getOrNull()

    private fun lines(agent: DeskAgentItem, page: AgentHistoryDto) =
        page.messages.toAgentLines(direct[agent.ref.sessionId].orEmpty()) { at -> clock(at, timeZone()) }

    private fun failed(what: String, result: CommandResult) = DeskNotice(
        text = "$what — ${(result as? CommandResult.Failed)?.reason.orEmpty().ifBlank { "no answer" }}",
        isError = true,
        retry = DeskRetry.None,
    )

    private fun CommandResult.toOutcome(): Outcome = when (this) {
        is CommandResult.Done -> Outcome.Done
        is CommandResult.Failed -> Outcome.Failed(reason)
    }
}
