package io.thernal.otto.core.daemon

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class CommandWireTest {
    @Test
    fun `the request is the op, the name and the args as the phone sends them`() {
        assertEquals(
            """{"op":"command","name":"switchAlias","args":{"sessionId":"s1","alias":"work"}}""",
            CommandWire.request("switchAlias", linkedMapOf("sessionId" to "s1", "alias" to "work")).toString(),
        )
        assertEquals(
            """{"op":"command","name":"continue","args":{"sessionId":"s\"1"}}""",
            CommandWire.request("continue", mapOf("sessionId" to "s\"1")).toString(),
        )
        val file = buildJsonObject {
            put("name", "crash.log")
            put("kind", "file")
            put("path", "/tmp/crash.log")
        }
        assertEquals(
            """{"op":"command","name":"send","args":{"sessionId":"s1","text":"","attachments":[{"name":"crash.log","kind":"file","path":"/tmp/crash.log"}]}}""",
            CommandWire.request("send", linkedMapOf("sessionId" to "s1", "text" to ""), listOf(file)).toString(),
        )
    }

    @Test
    fun `done carries the message and error carries the reason`() {
        assertEquals(
            CommandResult.Done("on main, clean"),
            CommandWire.result("""{"reply":"done","message":"on main, clean"}"""),
        )
        assertEquals(CommandResult.Done(""), CommandWire.result("""{"reply":"done"}"""))
        assertEquals(
            CommandResult.Failed("no such session"),
            CommandWire.result("""{"reply":"error","message":"no such session"}"""),
        )
    }

    @Test
    fun `a daemon that does not know the op is one clear reason`() {
        assertEquals(CommandResult.Failed(CommandWire.OLD_DAEMON), CommandWire.result(null))
        assertEquals(
            CommandResult.Failed(CommandWire.OLD_DAEMON),
            CommandWire.result("""{"reply":"error","message":"unknown variant `command`, expected one of `pair`"}"""),
        )
    }

    @Test
    fun `anything else is an unexpected reply`() {
        assertEquals(CommandResult.Failed("unexpected reply: nope"), CommandWire.result("nope"))
        assertEquals(
            CommandResult.Failed("unexpected reply: {\"reply\":\"node\"}"),
            CommandWire.result("""{"reply":"node"}"""),
        )
    }
}
