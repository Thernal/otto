package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.ActionDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.features.auth.api.domain.model.MacPin
import io.thernal.otto.features.otto.impl.OttoFixtures
import io.thernal.otto.features.otto.impl.data.model.OttoActionEntity
import io.thernal.otto.features.otto.impl.domain.model.OttoAction
import io.thernal.otto.features.otto.impl.domain.model.OttoActionArg
import io.thernal.otto.features.otto.impl.domain.model.OttoActionInputKind
import io.thernal.otto.features.otto.impl.domain.model.OttoActionState
import io.thernal.otto.features.otto.impl.domain.model.OttoActionTrust
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class OttoActionEntityMapperTest {
    @Test
    fun `a done card is kept and read back with its inputs and arguments and result`() {
        val card = assertNotNull(DONE.toDto().toOttoActionEntity(id = "-a").read())

        assertEquals("-a", card.id)
        assertEquals(OttoActionState.Done, card.state)
        assertEquals("MacBook Pro", card.mac)
        assertEquals("-task", card.taskId)
        assertEquals(listOf(OttoActionArg.Value("tag"), OttoActionArg.Input("version")), card.run.args)
        val kinds = card.inputs.map { input -> input.kind }
        assertEquals(listOf(OttoActionInputKind.Text, OttoActionInputKind.Choice), kinds)
        assertEquals(listOf("Fixes", "New features"), card.inputs.last().options)
        assertEquals(0, card.result?.exitCode)
        assertEquals("tagged", card.result?.output)
    }

    @Test
    fun `a card with no arguments or inputs or script or result reads back empty`() {
        val card = assertNotNull(BARE.toDto().toOttoActionEntity(id = "-b").read())

        assertEquals(emptyList(), card.run.args)
        assertEquals(emptyList(), card.inputs)
        assertNull(card.run.script)
        assertNull(card.result)
        assertNull(card.taskId)
    }

    @Test
    fun `a card whose kept json is not readable is dropped`() {
        val entity = DONE.toDto().toOttoActionEntity(id = "-a").copy(run = "{")

        assertNull(entity.read())
    }

    @Test
    fun `a card changed after it was kept has a computed digest that is not the Mac's`() {
        val entity = DONE.toDto().toOttoActionEntity(id = "-a")
        val altered = entity.copy(run = entity.run.replace("tag", "push"))

        val card = assertNotNull(altered.read())

        assertEquals(entity.digest, card.digest)
        assertNotEquals(card.digest, card.computedDigest)
    }

    @Test
    fun `a card's kid and signature are kept and checked against the pin each time it is read`() {
        val keys = """"kid":"${OttoFixtures.KID}","signature":"${OttoFixtures.SIGNATURE}","createdAt""""
        val entity = DONE.replace("\"createdAt\"", keys).toDto().toOttoActionEntity(id = "-a")
        val unsigned = DONE.toDto().toOttoActionEntity(id = "-a")

        assertEquals(OttoFixtures.KID, entity.kid)
        assertEquals(OttoFixtures.SIGNATURE, entity.signature)
        assertEquals(OttoActionTrust.Verified, entity.read(pin = OttoFixtures.pin())?.trust)
        assertEquals(OttoActionTrust.NoPin, entity.read()?.trust)
        assertEquals(OttoActionTrust.Unsigned, unsigned.read(pin = OttoFixtures.pin())?.trust)
    }

    /** Read with [pin] as the keys pinned for its Mac: none by default. */
    private fun OttoActionEntity.read(pin: MacPin? = null): OttoAction? {
        return toOttoAction(pin = pin, verifier = OttoFixtures.verifier)
    }

    private fun String.toDto(): ActionDto {
        return ProtocolJson.decodeFromString(deserializer = ActionDto.serializer(), string = this)
    }
}

private const val DONE = """
{"macId":"m","mac":"MacBook Pro","taskId":"-task","title":"Tag","purpose":"p","kind":"command",
"run":{"program":"/usr/bin/git","args":[{"value":"tag"},{"input":"version"}],"cwd":"~"},
"inputs":[{"id":"version","label":"Version","kind":"text","placeholder":"2.4.0"},
{"id":"notes","label":"Notes","kind":"choice","options":["Fixes","New features"]}],
"digest":"DIGEST","state":"done","result":{"exitCode":0,"output":"tagged","at":5},
"createdAt":1,"expiresAt":2,"updatedAt":3}
"""

private const val BARE = """
{"macId":"m","mac":"MacBook Pro","title":"Disk","purpose":"p","kind":"command",
"run":{"program":"/usr/bin/df","cwd":"~"},"digest":"d","state":"open","createdAt":1,"expiresAt":2,"updatedAt":3}
"""
