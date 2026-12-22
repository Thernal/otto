package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.ChatEntryDto
import io.thernal.otto.core.protocol.InboxMessageDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.otto.impl.domain.model.OttoGlyph
import io.thernal.otto.features.otto.impl.domain.model.OttoSay
import io.thernal.otto.features.otto.impl.domain.model.OttoSayCommand
import io.thernal.otto.features.otto.impl.domain.model.OttoSayKey
import io.thernal.otto.features.otto.impl.domain.model.OttoSayLink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OttoSayMapperTest {
    @Test
    fun `a history entry's say is stored and maps every field`() {
        val message = entry(""","say":$SAY""").toOttoMessageEntity().toOttoMessage()

        assertEquals(
            OttoSay(
                title = "Which agent?",
                body = "Two are idle.",
                glyph = OttoGlyph.Asks,
                icon = "git",
                isOpen = true,
                link = OttoSayLink(label = "Open", route = "otto://agent/m/s"),
                keys = listOf(
                    OttoSayKey(
                        label = "Figma",
                        command = OttoSayCommand(name = "tell", macId = "m", args = mapOf("text" to "Figma")),
                        isPick = true,
                    ),
                ),
            ),
            message.say,
        )
    }

    @Test
    fun `an inbox message's say is stored too`() {
        val message = ProtocolJson.decodeFromString<InboxMessageDto>(
            """{"kind":"otto","macId":"m","mac":"Heron","sessionId":"s","accountId":"","alias":"personal",
            "project":"Otto","title":"Otto","text":"**Sent**","createdAt":1,"say":{"title":"Sent"}}""",
        ).toOttoMessageEntity(key = "k").toOttoMessage()

        assertEquals("Sent", message.say?.title)
    }

    @Test
    fun `a message without a say stays plain text`() {
        val entity = entry("").toOttoMessageEntity()

        assertNull(entity.say)
        assertNull(entity.toOttoMessage().say)
        assertEquals("hello", entity.toOttoMessage().text)
    }

    @Test
    fun `each glyph maps and an unknown one is left out`() {
        val glyphs = listOf("working", "asks", "permission", "stuck", "done", "failed", "moon").map { glyph ->
            entry(""","say":{"title":"t","glyph":"$glyph"}""").say?.toOttoSay()?.glyph
        }

        assertEquals(OttoGlyph.entries + null, glyphs)
    }

    @Test
    fun `only the manager's commands are drawn as keys`() {
        val names = listOf("tell", "agentStart", "agentAnswer", "agentClear", "agentClose", "agentKeys", "unpair")
        val keys = names.joinToString(",") { name -> """{"label":"$name","command":{"name":"$name","macId":"m"}}""" }

        val say = entry(""","say":{"title":"t","keys":[$keys]}""").say?.toOttoSay()

        assertEquals(names - "unpair", say?.keys?.map { key -> key.command.name })
    }

    @Test
    fun `a stored say that cannot be read leaves the plain message`() {
        assertNull("not json".toOttoSay())
    }

    private fun entry(fields: String): ChatEntryDto {
        return ProtocolJson.decodeFromString("""{"id":"1","role":"assistant","text":"hello","at":1$fields}""")
    }

    private companion object {
        const val SAY = """{"title":"Which agent?","body":"Two are idle.","glyph":"asks","icon":"git","open":true,
            "link":{"label":"Open","route":"otto://agent/m/s"},
            "keys":[{"label":"Figma","pick":true,"command":{"name":"tell","macId":"m","args":{"text":"Figma"}}}]}"""
    }
}
