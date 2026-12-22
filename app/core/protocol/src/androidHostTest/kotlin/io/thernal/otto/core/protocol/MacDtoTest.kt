package io.thernal.otto.core.protocol

import kotlin.test.Test
import kotlin.test.assertEquals

class MacDtoTest {
    @Test
    fun `a computer with no aliases reads as one with none`() {
        val written = """{"name":"Quiet Heron","startedAt":1,"lastSeenAt":2}"""

        val mac = ProtocolJson.decodeFromString(MacDto.serializer(), written)

        assertEquals(emptyMap(), mac.aliases)
    }
}
