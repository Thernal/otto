package io.thernal.otto.core.daemon

import io.thernal.otto.core.protocol.ChatFileDto
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.nio.channels.Channels
import java.nio.channels.SocketChannel
import java.util.Base64
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Who wrote a chat message, as the daemon's archive says. */
@Serializable
enum class ChatRole {
    @kotlinx.serialization.SerialName("assistant")
    Assistant,

    @kotlinx.serialization.SerialName("owner")
    Owner,

    @kotlinx.serialization.SerialName("event")
    Event,
}

/**
 * The message an owner's message answers, or the part of it they quoted: [messageId] of the archive, the quoted
 * [text] (up to 280 characters), its [author] (`owner`, `otto`, `worker` or `event`) and the [taskId] it belongs to.
 */
@Serializable
data class ChatReplyTo(
    val messageId: String,
    val text: String,
    val author: String,
    val taskId: String? = null,
)

/** One message of the chat with Otto, from the daemon's archive (`~/.config/otto/assistant/chat.jsonl`). */
@Serializable
data class ChatEntry(
    val id: String,
    val role: ChatRole,
    val text: String,
    val taskId: String? = null,
    val aboutTaskId: String? = null,
    val source: String? = null,
    /** The file this message hands the owner; its [ChatFileDto.path] is this Mac's own copy. */
    val file: ChatFileDto? = null,
    /** Kept for its task's thread only: never shown. */
    @kotlinx.serialization.SerialName("quiet")
    val isQuiet: Boolean = false,
    val at: Long,
    /** What the owner's message answers; an old daemon sends none. */
    val replyTo: ChatReplyTo? = null,
    /** `work` for a Work main-chat line; absent for Personal's (and from an old daemon). */
    val profile: String? = null,
)

/**
 * The Otto daemon on this computer, over its [DaemonEndpoint]: one JSON request per connection, JSON replies line by
 * line — the same protocol `otto chat` and `otto send` use.
 */
class Daemon(
    private val endpoint: DaemonEndpoint = DaemonEndpoint.of(),
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** The daemon behind the Unix socket [socket]. */
    constructor(socket: File) : this(DaemonEndpoint.Unix(socket))

    /** Whether a daemon answers on this computer; a socket or link file a dead daemon left is not one. */
    fun isPresent(): Boolean = runCatching { open().close() }.isSuccess

    /** Every chat message: the last ones, then each new one; fails where Otto does not run on this Mac. */
    fun chat(): Flow<ChatEntry> = replies(request = buildJsonObject { put(key = "op", value = "chat") }) { reply ->
        if (reply.text("reply") == "chat") {
            json.decodeFromJsonElement(deserializer = ChatEntry.serializer(), element = reply.getValue("entry"))
        } else {
            null
        }
    }

    /**
     * This computer's daemon, live: `hello`, a `snapshot` (or the changes after [since], when the run is the same), then
     * a `change` for each change and a `ping` every 5 seconds. Ends when the daemon closes the connection and fails
     * where it does not run.
     */
    fun subscribe(since: Since? = null): Flow<LinkEvent> = replies(
        buildJsonObject {
            put(key = "op", value = "subscribe")
            since?.let { last ->
                put(
                    key = "since",
                    element = buildJsonObject {
                        put(key = "run", value = last.run)
                        put(key = "rev", value = last.rev)
                    },
                )
            }
        },
    ) { reply -> reply.toLinkEvent() }

    /**
     * This window, open as long as the flow is collected: each thing an agent asks of its tabs, to be answered with
     * [tabDone]. Fails where the daemon does not run or is too old to know it.
     */
    fun windowOrders(): Flow<TabOrder> = replies(buildJsonObject { put(key = "op", value = "window") }) { reply ->
        reply.toTabOrder()
    }

    /** What became of the order [id]: done, or not for [problem]. */
    suspend fun tabDone(
        id: Long,
        problem: String?,
    ): String = done(
        buildJsonObject {
            put(key = "op", value = "tabDone")
            put(key = "id", value = id)
            problem?.let { put(key = "problem", value = it) }
        },
    )

    /**
     * The page of the chat's archive older than [before] (the newest page without it); `null` where the daemon cannot
     * give one — too old to know commands, or Otto not here.
     */
    suspend fun history(before: String?): ChatPage? {
        val result = command(name = "ottoHistory", args = before?.let { mapOf("before" to it) }.orEmpty())
        val output = (result as? CommandResult.Done)?.message ?: return null
        return runCatching { json.decodeFromString(deserializer = ChatPage.serializer(), string = output) }.getOrNull()
    }

    /** Answers an ask of a Mac; the daemon writes it where the Mac reads it. */
    suspend fun answer(
        askId: String,
        reply: AskReply,
    ): String = done(
        buildJsonObject {
            put(key = "op", value = "answer")
            put(key = "askId", value = askId)
            put(key = "answer", element = reply.toJson())
        },
    )

    /**
     * Runs command [name] with [args] on this Mac, as the phone's signed `/commands` would. Never throws: how it ended
     * is the result, and a daemon too old to know the op is [CommandWire.OLD_DAEMON].
     */
    suspend fun command(
        name: String,
        args: Map<String, String>,
        attachments: List<JsonObject> = emptyList(),
    ): CommandResult = withContext(dispatcher) {
        try {
            open().use { channel ->
                val request = CommandWire.request(name = name, args = args, attachments = attachments)
                CommandWire.result(send(channel = channel, request = request).readLine())
            }
        } catch (problem: DaemonException) {
            CommandResult.Failed(problem.message.orEmpty())
        } catch (problem: IOException) {
            CommandResult.Failed(problem.message ?: "the daemon could not be reached")
        }
    }

    private fun <T : Any> replies(
        request: JsonObject,
        read: (JsonObject) -> T?,
    ): Flow<T> = callbackFlow {
        val channel = open()
        val reader = send(channel = channel, request = request)
        val job = launch(dispatcher) {
            val ended = runCatching {
                while (true) {
                    val line = reader.readLine() ?: break
                    val reply = json.parseToJsonElement(line).jsonObject
                    if (reply.text("reply") == "error") {
                        throw DaemonException(reply.text("message").orEmpty())
                    }
                    val event = read(reply)
                    // The loopback link refuses a wrong token with `rejected`, which only a pairing otherwise reads.
                    if (event == null && reply.text("reply") == "rejected") {
                        throw DaemonException(reply.text("reason").orEmpty())
                    }
                    event?.let { trySend(it) }
                }
            }.exceptionOrNull()
            // The collector leaving closes the socket under the read: that is the end, not a failure.
            close(ended.takeIf { channel.isOpen })
        }
        awaitClose {
            job.cancel()
            channel.close()
        }
    }.flowOn(dispatcher)

    /**
     * The owner's words to Otto — here, or relayed to Otto's Mac, about [taskId] when it is its question — with the
     * files [attachments] names (as [upload] answered them), as the answer to [replyTo] when it has one;
     * the daemon's answer line.
     */
    suspend fun tell(
        text: String,
        taskId: String? = null,
        attachments: List<JsonObject> = emptyList(),
        replyTo: ChatReplyTo? = null,
    ): String = done(
        buildJsonObject {
            put(key = "op", value = "tell")
            put(key = "text", value = text)
            taskId?.let { put(key = "taskId", value = it) }
            put(key = "source", value = "desktop")
            // An old daemon ignores it.
            replyTo?.let { answered ->
                val quote = json.encodeToJsonElement(serializer = ChatReplyTo.serializer(), value = answered)
                put(key = "replyTo", element = quote)
            }
            if (attachments.isNotEmpty()) {
                put(key = "attachments", element = JsonArray(attachments))
            }
        },
    )

    /**
     * Gives the daemon file [name]'s [bytes] to keep under `~/.cache/otto-work/attachments/<date>/`; it answers the
     * attachment a [tell] carries. A daemon too old to know the op is [UploadResult.OldDaemon].
     */
    suspend fun upload(
        name: String,
        bytes: ByteArray,
    ): UploadResult = withContext(dispatcher) {
        val request = buildJsonObject {
            put(key = "op", value = "upload")
            put(key = "name", value = name)
            put(key = "data", value = Base64.getEncoder().encodeToString(bytes))
        }
        try {
            open().use { channel ->
                val line = send(channel = channel, request = request).readLine() ?: return@use UploadResult.OldDaemon
                val reply = json.parseToJsonElement(line).jsonObject
                val message = reply.text("message").orEmpty()
                when (reply.text("reply")) {
                    "uploaded" -> reply["attachment"]?.jsonObject?.let(UploadResult::Uploaded)
                        ?: UploadResult.Failed("unexpected reply: $line")

                    "error" -> if (UNKNOWN_OP in message) {
                        UploadResult.OldDaemon
                    } else {
                        UploadResult.Failed(message)
                    }

                    else -> UploadResult.Failed("unexpected reply: $line")
                }
            }
        } catch (problem: DaemonException) {
            UploadResult.Failed(problem.message.orEmpty())
        } catch (problem: IOException) {
            UploadResult.Failed(problem.message ?: "the daemon could not be reached")
        }
    }

    /** This computer's name, as the daemon keeps it (`device.json`). */
    suspend fun name(): String = done(buildJsonObject { put(key = "op", value = "name") })

    /** Gives this computer the name [name]; the daemon refuses one that breaks the rules and answers the name it kept. */
    suspend fun rename(name: String): String = done(
        buildJsonObject {
            put(key = "op", value = "rename")
            put(key = "name", value = name)
        },
    )

    /**
     * Opens a pairing: first [PairEvent.Open] with the code and the QR's address, then how it ended — a phone claimed it
     * ([PairEvent.Paired]), the daemon turned it down ([PairEvent.Rejected]) or nobody did in time ([PairEvent.Expired]).
     * Fails where the daemon does not run.
     */
    fun pair(): Flow<PairEvent> = replies(
        buildJsonObject {
            put(key = "op", value = "pair")
            put(key = "newOwner", value = false)
        },
    ) { reply -> reply.toPairEvent() }

    /** `status`, `interrupt`, `renew` or `restart` of Otto's session. */
    suspend fun assistant(action: String): String = done(
        buildJsonObject {
            put(key = "op", value = "assistant")
            put(key = "action", value = action)
        },
    )

    private suspend fun done(request: JsonObject): String = withContext(dispatcher) {
        open().use { channel ->
            val line = send(
                channel = channel,
                request = request,
            ).readLine() ?: throw DaemonException("the daemon closed the connection")
            val reply = json.parseToJsonElement(line).jsonObject
            when (reply.text("reply")) {
                "done" -> reply.text("message").orEmpty()
                "error" -> throw DaemonException(reply.text("message").orEmpty())
                "rejected" -> throw DaemonException(reply.text("reason").orEmpty())
                else -> throw DaemonException("unexpected reply: $line")
            }
        }
    }

    private fun open(): SocketChannel = endpoint.open()

    private fun send(
        channel: SocketChannel,
        request: JsonObject,
    ): BufferedReader {
        val writer = Channels.newWriter(channel, Charsets.UTF_8)
        writer.write(request.toString() + "\n")
        writer.flush()
        return Channels.newReader(channel, Charsets.UTF_8).buffered()
    }
}

/** What the daemon refused or could not do, in its words. */
class DaemonException(message: String) : Exception(message)

private const val UNKNOWN_OP = "unknown variant"
