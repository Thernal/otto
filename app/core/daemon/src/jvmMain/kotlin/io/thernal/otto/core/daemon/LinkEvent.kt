package io.thernal.otto.core.daemon

import kotlinx.serialization.json.JsonElement

/** Where an item came from: this computer's own daemon memory, or the daemon's mirror of Firebase. */
enum class Src { Local, Remote }

/** The identity of an item: its topic, the computer it belongs to (`null` for the account's own) and its key. */
data class ItemKey(val topic: String, val macId: String?, val key: String)

/** One item as the daemon's `snapshot` and `change` carry it; [value] is `null` when it is gone. */
data class LinkItem(val id: ItemKey, val value: JsonElement?, val src: Src, val at: Long)

/** The daemon's `since` for a `subscribe`: the run and the last `rev` this client holds. */
data class Since(val run: String, val rev: Long)

/** A line of the daemon's `subscribe` stream (`protocol/local.md`). */
sealed interface LinkEvent {
    /** First line: the link's version, this daemon's run (new at each start), its computer. */
    data class Hello(val link: Int, val run: String, val macId: String, val name: String) : LinkEvent

    /** The whole truth for the topics asked, at [rev]. */
    data class Snapshot(val rev: Long, val items: List<LinkItem>) : LinkEvent

    /** One change at [rev]. */
    data class Change(val rev: Long, val item: LinkItem) : LinkEvent

    /** Every 5 s: the daemon is there. */
    data class Ping(val rev: Long) : LinkEvent
}
