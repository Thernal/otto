package io.thernal.otto.core.protocol

import kotlin.test.Test
import kotlin.test.assertEquals

class AssistantNodeTest {
    private fun assistant(
        macId: String,
        state: String,
    ): String {
        return """"macId":"$macId","mac":"$macId","alias":"work","state":"$state","updatedAt":1"""
    }

    @Test
    fun `each computer's child is one Otto, and the node's own fields do not repeat it`() {
        val node = """{${assistant("m1", "idle")},"m1":{${assistant("m1", "working")}},""" +
            """"m2":{${assistant("m2", "idle")}}}"""

        val ottos = ProtocolJson.parseToJsonElement(node).toAssistants()

        assertEquals(listOf("m1", "m2"), ottos.map { otto -> otto.macId })
        assertEquals(AssistantState.Working, ottos.first().state)
    }

    @Test
    fun `an older daemon's own fields are its Otto`() {
        val node = """{${assistant("m3", "idle")},"m1":{${assistant("m1", "idle")}}}"""

        val ottos = ProtocolJson.parseToJsonElement(node).toAssistants()

        assertEquals(listOf("m1", "m3"), ottos.map { otto -> otto.macId })
    }
}
