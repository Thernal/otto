package io.thernal.otto.desktop.remote

import io.thernal.otto.core.daemon.ItemKey
import io.thernal.otto.core.daemon.LinkEvent
import io.thernal.otto.core.daemon.LinkItem
import io.thernal.otto.core.daemon.Src
import java.util.UUID
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonElement

/**
 * The same stream the daemon's `subscribe` gives, made from the database itself for a desktop with no daemon: each
 * topic's node is streamed (`text/event-stream`), kept as a tree, and turned into `hello`, one `snapshot` once every
 * topic has spoken, then a `change` per item that differs, with `src: remote` throughout. A topic whose stream drops
 * reopens after [retryMs]; one the rules refuse ends the whole link with the failure, so the desktop says why.
 */
internal class RemoteLink(
    private val client: RtdbClient,
    private val name: String,
    private val now: () -> Long = System::currentTimeMillis,
    private val retryMs: Long = RETRY_MS,
    private val pingMs: Long = PING_MS,
) {
    fun events(): Flow<LinkEvent> = channelFlow {
        val lock = Mutex()
        val held = HashMap<RemoteTopic, Map<ItemKey, JsonElement>>()
        var rev = 0L
        var isSnapshotSent = false
        send(LinkEvent.Hello(link = LINK, run = UUID.randomUUID().toString(), macId = "", name = name))

        suspend fun ProducerScope<LinkEvent>.update(topic: RemoteTopic, fresh: Map<ItemKey, JsonElement>) = lock.withLock {
            val before = held[topic]
            held[topic] = fresh
            if (isSnapshotSent) {
                before.orEmpty().keys.filterNot { it in fresh }.forEach { gone ->
                    send(LinkEvent.Change(++rev, LinkItem(gone, null, Src.Remote, now())))
                }
                fresh.filter { (key, value) -> before?.get(key) != value }.forEach { (key, value) ->
                    send(LinkEvent.Change(++rev, LinkItem(key, value, Src.Remote, now())))
                }
            } else if (held.size == RemoteTopic.entries.size) {
                isSnapshotSent = true
                val items = held.values.flatMap { it.entries }.map { (key, value) -> LinkItem(key, value, Src.Remote, now()) }
                send(LinkEvent.Snapshot(++rev, items))
            }
        }

        RemoteTopic.entries.forEach { topic ->
            launch { follow(topic) { fresh -> update(topic, fresh) } }
        }
        launch {
            while (isActive) {
                delay(pingMs)
                lock.withLock { send(LinkEvent.Ping(rev)) }
            }
        }
    }

    /** Streams [topic] again and again, [onItems] told its items each time the node changes. */
    private suspend fun follow(topic: RemoteTopic, onItems: suspend (Map<ItemKey, JsonElement>) -> Unit) {
        while (true) {
            var root: JsonElement? = null
            var refused: HttpFailure? = null
            client.stream(topic.path)
                // Anything else (a dropped network, a revoked token) is only a reason to open the stream again.
                .catch { problem -> if (problem is HttpFailure && problem.status in DENIED) refused = problem }
                .collect { event ->
                    when (event) {
                        is RtdbEvent.Put -> root = root.setAt(event.path.segments(), event.data)
                        is RtdbEvent.Patch -> event.data.forEach { (child, value) ->
                            root = root.setAt(event.path.segments() + child, value)
                        }
                        RtdbEvent.KeepAlive -> Unit
                    }
                    if (event !is RtdbEvent.KeepAlive) onItems(topic.items(root))
                }
            val failure = refused
            if (failure != null) {
                if (!topic.isOptional) throw failure
                onItems(emptyMap())
                delay(retryMs * REFUSED_RETRIES)
            } else {
                delay(retryMs)
            }
        }
    }
}

private fun String.segments(): List<String> = trim('/').split('/').filter { it.isNotEmpty() }

private val DENIED = setOf(401, 403)
private const val LINK = 2
private const val RETRY_MS = 3_000L
private const val PING_MS = 5_000L
private const val REFUSED_RETRIES = 20
