package io.thernal.otto.desktop.board

import io.thernal.otto.core.daemon.ItemKey
import io.thernal.otto.core.daemon.LinkEvent
import io.thernal.otto.core.daemon.LinkItem
import io.thernal.otto.core.daemon.Since
import io.thernal.otto.core.daemon.Src
import kotlinx.serialization.json.JsonElement

/** An item the store holds. */
data class StoreItem(val value: JsonElement, val src: Src, val at: Long)

/**
 * The desktop's one store: every item the daemon sends, keyed by (topic, macId, key), the source of the read model.
 *
 * - **One source per item:** this computer's items are the daemon's own (`local`); a remote item of this [macId], or one
 *   whose key a local item already holds, is the echo of a local change and is dropped, so a session is never two rows.
 * - **Order:** within a [run], a change whose `rev` is not above the last is old and dropped. A `hello` of another run
 *   forgets the position (not the rows: they stay until the new snapshot replaces them, so the list never flickers).
 * - A snapshot is the whole truth: an item it does not list is gone.
 */
data class DeskStore(
    val run: String? = null,
    val rev: Long = -1,
    val macId: String? = null,
    val items: Map<ItemKey, StoreItem> = emptyMap(),
) {
    /** The `since` to subscribe with after a break; `null` before anything was heard. */
    val since: Since? get() = run?.takeIf { rev >= 0 }?.let { Since(it, rev) }

    /** The store after [event]; [Ping] changes nothing here. */
    fun with(event: LinkEvent): DeskStore = when (event) {
        is LinkEvent.Hello ->
            if (event.run == run) copy(macId = event.macId) else copy(run = event.run, rev = -1, macId = event.macId)
        is LinkEvent.Snapshot -> {
            val fresh = HashMap<ItemKey, StoreItem>()
            event.items.forEach { item -> fresh.apply(item) }
            copy(rev = event.rev, items = fresh)
        }
        is LinkEvent.Change ->
            if (event.rev <= rev) {
                this
            } else {
                val next = HashMap(items)
                next.apply(event.item)
                copy(rev = event.rev, items = next)
            }
        is LinkEvent.Ping -> this
    }

    private fun MutableMap<ItemKey, StoreItem>.apply(item: LinkItem) {
        val held = this[item.id]
        val value = item.value
        val echo = item.src == Src.Remote && (item.id.macId == macId && macId != null || held?.src == Src.Local)
        when {
            echo -> Unit
            value == null || value is kotlinx.serialization.json.JsonNull -> remove(item.id)
            else -> put(item.id, StoreItem(value, item.src, item.at))
        }
    }
}
