package io.thernal.otto.desktop.board

import io.thernal.otto.core.daemon.ItemKey
import io.thernal.otto.core.daemon.LinkEvent
import io.thernal.otto.core.daemon.LinkItem
import io.thernal.otto.core.daemon.Since
import io.thernal.otto.core.daemon.Src
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

class BoardTest {
    private fun item(topic: String, macId: String?, key: String, value: String?, src: Src = Src.Local) =
        LinkItem(ItemKey(topic, macId, key), value?.let { Json.parseToJsonElement(it) }, src, 0)

    private fun store(vararg items: LinkItem): DeskStore =
        DeskStore().with(LinkEvent.Hello(2, "r1", "m1", "home-mac")).with(LinkEvent.Snapshot(1, items.toList()))

    @Test
    fun `the closed agents are read by computer and session`() {
        val board = store(item("archive", "m1", "s1", """{"name":"Push routes","closed":5,"state":"done"}""")).toBoard()
        assertEquals("Push routes", board.archive["m1"]?.get("s1")?.name)
    }

    @Test
    fun `an item is decoded with the protocol's DTOs and unknown keys are ignored`() {
        val board = store(
            item("macs", "m1", "m1", """{"name":"home-mac","aliases":{"work":"acc-work"},"startedAt":1,"lastSeenAt":2,"future":true}"""),
            item("assistant", "m1", "assistant", """{"macId":"m1","mac":"home-mac","alias":"work","state":"working","updatedAt":3}"""),
        ).toBoard()
        assertEquals("home-mac", board.macs.getValue("m1").name)
        assertEquals(setOf("m1"), board.assistants.keys)
    }

    @Test
    fun `an item that does not decode is left out and a gone one is removed`() {
        val ok = item("tasks", null, "t", """{"title":"A","state":"running","createdAt":1,"updatedAt":2}""")
        val bad = item("tasks", null, "u", """{"title":1}""")
        val held = store(ok, bad)
        assertEquals(setOf("t"), held.toBoard().tasks.keys)
        val gone = held.with(LinkEvent.Change(2, item("tasks", null, "t", null)))
        assertEquals(0, gone.toBoard().tasks.size)
        assertTrue(store().toBoard().assistants.isEmpty())
    }

    @Test
    fun `live sessions are kept by Mac then by session`() {
        val board = store(
            item("live", "m1", "s1", """{"accountId":"a","alias":"work","project":"p","cwd":"~","state":"idle","updatedAt":1}"""),
        ).toBoard()
        assertEquals("p", board.live.getValue("m1").getValue("s1").project)
    }

    @Test
    fun `one session sent local and as a remote echo is one row, in either order`() {
        val local = """{"accountId":"a","alias":"work","project":"p","cwd":"~","state":"working","updatedAt":2}"""
        val echo = """{"accountId":"a","alias":"work","project":"p","cwd":"~","state":"idle","updatedAt":1}"""
        val first = store(item("live", "m1", "s1", local)).with(LinkEvent.Change(2, item("live", "m1", "s1", echo, Src.Remote)))
        assertEquals(1, first.toBoard().live.getValue("m1").size)
        assertEquals("working", first.toBoard().live.getValue("m1").getValue("s1").state.name.lowercase())
        // The echo came first: the local item takes its place, and a remote item of another computer stays its own.
        val other = store(item("live", "m2", "s1", echo, Src.Remote)).with(LinkEvent.Change(2, item("live", "m1", "s1", local)))
        assertEquals(setOf("m1", "m2"), other.toBoard().live.keys)
        val ownRemote = store().with(LinkEvent.Change(2, item("live", "m1", "s9", echo, Src.Remote)))
        assertEquals(0, ownRemote.toBoard().live.size)
    }

    @Test
    fun `changes keep rev order within a run and a snapshot is the whole truth`() {
        fun task(title: String): JsonElement = Json.parseToJsonElement("""{"title":"$title","state":"running","createdAt":1,"updatedAt":2}""")
        val base = store(LinkItem(ItemKey("tasks", null, "t"), task("A"), Src.Local, 0))
        val newer = base.with(LinkEvent.Change(5, LinkItem(ItemKey("tasks", null, "t"), task("B"), Src.Local, 0)))
        val older = newer.with(LinkEvent.Change(4, LinkItem(ItemKey("tasks", null, "t"), task("C"), Src.Local, 0)))
        assertEquals("B", older.toBoard().tasks.getValue("t").title)
        assertEquals(Since("r1", 5), older.since)
        // A new run forgets the position, keeps the rows until its snapshot, which replaces them.
        val restarted = older.with(LinkEvent.Hello(2, "r2", "m1", "home-mac"))
        assertEquals(1, restarted.toBoard().tasks.size)
        assertNull(restarted.since)
        assertEquals(0, restarted.with(LinkEvent.Snapshot(0, emptyList())).toBoard().tasks.size)
    }
}
