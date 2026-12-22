package io.thernal.otto.desktop.board

import io.thernal.otto.core.daemon.AskReply
import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.daemon.CommandWire
import io.thernal.otto.core.daemon.Daemon
import io.thernal.otto.core.daemon.DaemonException
import io.thernal.otto.core.daemon.DaemonFiles
import io.thernal.otto.core.daemon.LinkEvent
import io.thernal.otto.core.daemon.TabOrder
import io.thernal.otto.core.daemon.UploadResult
import io.thernal.otto.desktop.Outcome
import io.thernal.otto.desktop.desk.DeskOutgoing
import io.thernal.otto.desktop.remote.RemoteDesk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/** Where the board's items come from now. */
enum class BoardSource {
    /** This computer's daemon, over its socket. */
    Local,

    /** The database itself, as a signed-in desktop added from a phone (no daemon on this computer). */
    Remote,

    /** Neither is answering. */
    None,
}

/** The board, and whether the daemon is there to keep it fresh; [lostAt] is when it was last heard (millis). */
data class BoardState(
    val board: Board = Board(),
    val isConnected: Boolean = false,
    val lostAt: Long? = null,
    /** This Mac's id, from the daemon's `mac-id` file; `null` where it cannot be read. */
    val macId: String? = null,
    /** Where [board] comes from; with [BoardSource.None] and no daemon here, the window offers the remote sign-in. */
    val source: BoardSource = BoardSource.None,
    /** Whether a daemon answers on this computer. */
    val isDaemonHere: Boolean = true,
)

/**
 * The dashboard's data: the daemon's `subscribe` stream folded into the [DeskStore], reconnected every 3 seconds with
 * `since` (a daemon of the same run replays the gap, a new one sends a snapshot), and the answers back. The daemon is
 * "not here" when the connection fails or nothing, a `ping` included, is heard for 15 seconds.
 *
 * With no daemon on this computer and a [remote], the board reads the database instead (`src: remote`); the moment a
 * daemon answers its socket the remote stream stops and the daemon's snapshot replaces its items — the store keeps the
 * rows until then, so the list does not flicker.
 */
class BoardModel(
    private val scope: CoroutineScope,
    private val daemon: Daemon = Daemon(),
    private val now: () -> Long = System::currentTimeMillis,
    private val macId: () -> String? = ::readMacId,
    private val silenceMs: Long = SILENCE_MS,
    private val remote: RemoteDesk? = null,
) {
    private val mutable = MutableStateFlow(BoardState())
    private var store = DeskStore()
    private var heardAt = 0L

    /** The current state. */
    val state: StateFlow<BoardState> = mutable.asStateFlow()

    /** Starts following the daemon. */
    fun start() {
        scope.launch(Dispatchers.IO) { mutable.update { it.copy(macId = macId()) } }
        scope.launch {
            while (isActive) {
                delay(WATCH_MS)
                val silent = heardAt > 0 && now() - heardAt > silenceMs
                if (silent) {
                    mutable.update { if (it.isConnected) it.copy(isConnected = false, lostAt = heardAt) else it }
                }
            }
        }
        scope.launch {
            while (isActive) {
                // Without a remote there is nothing to choose between, so the socket is not probed.
                if (remote == null || isDaemonPresent()) {
                    mutable.update { it.copy(isDaemonHere = true) }
                    follow(daemon.subscribe(store.since), BoardSource.Local)
                } else {
                    mutable.update { it.copy(isDaemonHere = false) }
                    followRemote(remote)
                }
                mutable.update { it.copy(isConnected = false, lostAt = it.lostAt ?: now(), source = BoardSource.None) }
                delay(RETRY_MS)
            }
        }
    }

    /** The remote stream, until it ends or a daemon starts on this computer. */
    private suspend fun followRemote(remote: RemoteDesk) = coroutineScope {
        val reading = launch { follow(remote.events(), BoardSource.Remote) }
        while (reading.isActive && !isDaemonPresent()) {
            delay(WATCH_MS)
        }
        reading.cancelAndJoin()
    }

    /** Off the UI thread: on Windows it reads WSL2's files and connects over the loopback. */
    private suspend fun isDaemonPresent(): Boolean = withContext(Dispatchers.IO) { daemon.isPresent() }

    private suspend fun follow(events: Flow<LinkEvent>, source: BoardSource) {
        events.catch { }.collect { event ->
            heardAt = now()
            val next = store.with(event)
            val drew = event is LinkEvent.Snapshot || event is LinkEvent.Change
            val moved = next != store
            store = next
            mutable.update {
                it.copy(
                    board = if (drew && moved) next.toBoard() else it.board,
                    isConnected = true,
                    lostAt = null,
                    source = source,
                )
            }
        }
    }

    /** Answers an ask; how it ended is the result, for the card that was pressed. */
    suspend fun answer(askId: String, reply: AskReply): Outcome {
        if (remote != null && state.value.source == BoardSource.Remote) {
            return remote.answer(askId, reply)
        }
        val problem = runCatching { daemon.answer(askId, reply) }.exceptionOrNull()
        return problem?.let { Outcome.Failed(it.message.orEmpty()) } ?: Outcome.Done
    }

    /** Runs a command on this computer through its daemon, or, reading remotely, signed on a computer the database lists; how it ended is the result. */
    suspend fun command(name: String, args: Map<String, String>): CommandResult {
        if (remote == null || state.value.source != BoardSource.Remote) {
            return daemon.command(name, args)
        }
        val target = args["macId"] ?: remote.anyComputer() ?: return CommandResult.Failed("No computer is known to run it")
        return remote.command(target, name, args)
    }

    /**
     * What agents ask of this window's tabs, through this computer's daemon: connected again after a break, and rarely
     * tried where the daemon is too old to know windows.
     */
    fun windowOrders(): Flow<TabOrder> = flow {
        while (true) {
            var problem: Throwable? = null
            emitAll(daemon.windowOrders().catch { problem = it })
            delay(if (problem is DaemonException) OLD_DAEMON_MS else RETRY_MS)
        }
    }

    /** Tells the daemon what became of [order]; one it no longer waits for is let go. */
    suspend fun tabDone(order: TabOrder, problem: String?) {
        runCatching { daemon.tabDone(order.id, problem) }.onFailure { if (it is CancellationException) throw it }
    }

    /**
     * `send` to an agent with [files]: each given to this computer's daemon first (`upload`), then named in the
     * command. Read remotely there is no daemon here to keep them, so files are refused.
     */
    suspend fun sendFiles(args: Map<String, String>, files: List<DeskOutgoing>): CommandResult {
        if (remote != null && state.value.source == BoardSource.Remote) {
            return CommandResult.Failed("Files go to an agent only from a computer that runs Otto's daemon")
        }
        val attachments = mutableListOf<JsonObject>()
        for (file in files) {
            val bytes = withContext(Dispatchers.IO) { file.bytes() }
            when (val result = daemon.upload(file.name, bytes)) {
                is UploadResult.Uploaded -> attachments += result.attachment
                UploadResult.OldDaemon -> return CommandResult.Failed(CommandWire.OLD_DAEMON)
                is UploadResult.Failed -> return CommandResult.Failed("${file.name}: ${result.reason}")
            }
        }
        return daemon.command("send", args, attachments)
    }

    private companion object {
        const val RETRY_MS = 3_000L
        const val OLD_DAEMON_MS = 60_000L
        const val WATCH_MS = 1_000L
        const val SILENCE_MS = 15_000L
    }
}

/** The id the daemon made for this Mac once (`~/.config/otto/mac-id`), or `null` when there is none to read. */
private fun readMacId(): String? = runCatching {
    DaemonFiles.current.file("~/.config/otto/mac-id").readText().trim().takeIf { it.isNotEmpty() }
}.getOrNull()
