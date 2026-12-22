package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.ChatEntry
import io.thernal.otto.core.daemon.ChatReplyTo
import io.thernal.otto.core.daemon.ChatRole
import io.thernal.otto.core.daemon.Daemon
import io.thernal.otto.core.daemon.DaemonException
import io.thernal.otto.core.daemon.UploadResult
import io.thernal.otto.core.protocol.ChatAttachment
import io.thernal.otto.core.protocol.ChatFileDto
import io.thernal.otto.desktop.desk.DeskNotice
import io.thernal.otto.desktop.desk.DeskOutgoing
import io.thernal.otto.desktop.desk.DeskRetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/** Where this Mac stands to Otto. */
enum class Place {
    /** Not known yet. */
    Connecting,

    /** Otto runs here: the whole chat. */
    Here,

    /** Otto runs on another Mac: messages are relayed there, its reports come back. */
    Elsewhere,

    /** No daemon to talk to. */
    Offline,
}

/** One row of the window: a chat message, or a report Otto sent this Mac. */
data class Row(
    val id: String,
    val role: ChatRole,
    val text: String,
    val note: String,
    val at: Long,
    val taskId: String? = null,
    /** The file the message hands the owner. */
    val file: ChatFileDto? = null,
    /** What it answers, for the owner's messages. */
    val replyTo: ChatReplyTo? = null,
)

/** What the window shows. */
data class OttoState(
    val place: Place = Place.Connecting,
    val status: String = "",
    val rows: List<Row> = emptyList(),
    val sending: Boolean = false,
    /** `interrupt` or `renew` while the daemon has not answered. */
    val acting: String? = null,
    val notice: DeskNotice? = null,
    /** Every message of the archive is in [rows], not only the last ones the chat op sends. */
    val isHistoryLoaded: Boolean = false,
)

/** The desktop's state: the chat (or the reports) and Otto's status, kept fresh while the app runs. */
class OttoModel(
    private val scope: CoroutineScope,
    private val daemon: Daemon = Daemon(),
    private val reports: Reports = Reports(),
    private val store: AttachmentStore = AttachmentStore(),
) {
    private val mutable = MutableStateFlow(OttoState())

    /** The current state. */
    val state: StateFlow<OttoState> = mutable.asStateFlow()

    /** Connects and keeps the status fresh. */
    fun start() {
        scope.launch { follow() }
        scope.launch {
            while (isActive) {
                refreshStatus()
                delay(STATUS_EVERY_MS)
            }
        }
    }

    /**
     * Sends [text] to Otto, as the answer to [taskId]'s question when it has one, with [files]; the chat shows it once
     * the daemon archives it; [replyTo] is the message it answers. One at a time: a second send while one is on its way is refused, in a notice and in the
     * result.
     */
    suspend fun send(
        text: String,
        taskId: String? = null,
        files: List<DeskOutgoing> = emptyList(),
        replyTo: ChatReplyTo? = null,
    ): Outcome {
        val words = text.trim()
        if (words.isEmpty() && files.isEmpty()) {
            return Outcome.Failed("nothing to send")
        }
        if (state.value.sending) {
            val reason = "the last message is still being sent"
            mutable.update { it.copy(notice = DeskNotice("Not sent — $reason", isError = true, retry = DeskRetry.Send)) }
            return Outcome.Failed(reason)
        }
        mutable.update { it.copy(sending = true, notice = null) }
        var said = words
        val problem = runCatching {
            val (attachments, kept) = attach(files)
            said = ChatAttachment.join(text = words, attachments = kept).trim()
            daemon.tell(said, taskId, attachments, replyTo)
        }.exceptionOrNull()
        mutable.update {
            it.copy(
                sending = false,
                notice = problem?.let { error ->
                    DeskNotice("Not sent — ${error.message.orEmpty().ifBlank { "no answer" }}", isError = true, retry = DeskRetry.Send)
                },
            )
        }
        if (problem != null) {
            return Outcome.Failed(problem.message.orEmpty())
        }
        if (state.value.place == Place.Elsewhere) {
            mutable.update { it.copy(rows = it.rows + sent(said, replyTo)) }
        }
        return Outcome.Done
    }

    /**
     * [files] given to the daemon, which answers the attachments the message carries; where it is too old for that,
     * kept by the app in the daemon's place and named in the text instead. Throws on the first one refused.
     */
    private suspend fun attach(files: List<DeskOutgoing>): Pair<List<JsonObject>, List<ChatAttachment>> {
        val attachments = mutableListOf<JsonObject>()
        val kept = mutableListOf<ChatAttachment>()
        for (file in files) {
            val bytes = withContext(Dispatchers.IO) { file.bytes() }
            when (val result = daemon.upload(file.name, bytes)) {
                is UploadResult.Uploaded -> attachments += result.attachment
                UploadResult.OldDaemon -> {
                    val stored = withContext(Dispatchers.IO) { store.store(file.name, bytes) }
                    kept += ChatAttachment(name = stored.name, path = stored.path)
                }
                is UploadResult.Failed -> throw DaemonException("${file.name}: ${result.reason}")
            }
        }
        return attachments to kept
    }

    /** `interrupt` or `renew`; one at a time. The notice says how it ended. */
    suspend fun act(action: String): Outcome {
        if (state.value.acting != null) {
            return Outcome.Failed("the last action is still running")
        }
        mutable.update { it.copy(acting = action, notice = null) }
        val answer = runCatching { daemon.assistant(action) }
        val problem = answer.exceptionOrNull()
        val isStop = action == "interrupt"
        val notice = if (problem == null) {
            DeskNotice(if (isStop) "Stopped Otto's turn" else "Renewing Otto's session", isError = false)
        } else {
            DeskNotice(
                text = "${if (isStop) "Could not stop Otto's turn" else "Could not renew Otto's session"} — ${problem.message.orEmpty().ifBlank { "no answer" }}",
                isError = true,
                retry = if (isStop) DeskRetry.Stop else DeskRetry.Renew,
            )
        }
        mutable.update { it.copy(acting = null, notice = notice) }
        if (!notice.isError) {
            scope.launch {
                delay(CAPTION_MS)
                mutable.update { if (it.notice == notice) it.copy(notice = null) else it }
            }
        }
        refreshStatus()
        return problem?.let { Outcome.Failed(it.message.orEmpty()) } ?: Outcome.Done
    }

    /** Closes the notice. */
    fun dismissNotice() {
        mutable.update { it.copy(notice = null) }
    }

    private suspend fun follow() {
        while (scope.isActive) {
            var elsewhere = false
            daemon.chat()
                .catch { error ->
                    elsewhere = error.message.orEmpty().contains("does not run on this Mac")
                    mutable.update { it.copy(place = if (elsewhere) Place.Elsewhere else Place.Offline) }
                }
                .collect { entry ->
                    val isFirst = state.value.place != Place.Here
                    mutable.update { state ->
                        val rows = if (state.place == Place.Here) state.rows else emptyList()
                        val kept = rows.filterNot { it.id == entry.id }
                        state.copy(place = Place.Here, rows = if (entry.isQuiet) kept else kept + entry.toRow())
                    }
                    if (isFirst) {
                        scope.launch { loadHistory() }
                    }
                }
            if (elsewhere) {
                followReports()
            }
            delay(RETRY_MS)
        }
    }

    /**
     * The archive's older messages, page by page, under the last ones the chat op sent: a task's chat shows all that
     * was said about it, however long ago. A daemon too old to page it leaves the chat as it is.
     */
    private suspend fun loadHistory() {
        var before: String? = null
        do {
            val page = daemon.history(before) ?: return
            val older = page.messages.filterNot { it.isQuiet }.map { it.toRow() }
            mutable.update { state ->
                val known = state.rows.map(Row::id).toSet()
                state.copy(rows = (older.filterNot { it.id in known } + state.rows).sortedWith(compareBy(Row::at, Row::id)))
            }
            before = page.before
        } while (before != null && state.value.place == Place.Here)
        mutable.update { it.copy(isHistoryLoaded = true) }
    }

    private suspend fun followReports() {
        while (scope.isActive && state.value.place == Place.Elsewhere) {
            val known = state.value.rows.filter { it.role == ChatRole.Owner }
            val came = reports.all().map { Row(it.name, ChatRole.Assistant, it.text, "report", it.at) }
            mutable.update { it.copy(rows = (known + came).sortedBy(Row::at)) }
            delay(STATUS_EVERY_MS)
        }
    }

    private suspend fun refreshStatus() {
        val status = runCatching { daemon.assistant("status") }.getOrElse { it.message.orEmpty() }
        mutable.update { it.copy(status = status) }
    }

    private fun sent(text: String, replyTo: ChatReplyTo?) = Row(
        id = "sent-${System.currentTimeMillis()}",
        role = ChatRole.Owner,
        text = text,
        note = "sent",
        at = System.currentTimeMillis(),
        replyTo = replyTo,
    )

    private companion object {
        const val STATUS_EVERY_MS = 5_000L
        const val RETRY_MS = 3_000L
        const val CAPTION_MS = 3_000L
    }
}

/** A chat message as a row. */
fun ChatEntry.toRow(): Row = Row(
    id = id,
    role = role,
    text = text,
    note = listOfNotNull(source, taskId?.let { "task" }).joinToString(" · "),
    at = at,
    taskId = taskId ?: aboutTaskId,
    file = file,
    replyTo = replyTo,
)
