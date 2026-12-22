package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.Daemon
import io.thernal.otto.core.daemon.PairEvent
import io.thernal.otto.desktop.desk.DeskDevice
import io.thernal.otto.desktop.desk.DeskDeviceKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking

class DeviceModelTest {
    private val computer = DeskDevice("m1", DeskDeviceKind.Computer, "Quiet Heron", "Linux", "online", true, canRename = true)
    private val phone = DeskDevice("d1", DeskDeviceKind.Phone, "Kitchen phone", "Android · Pixel 9", "online", true, canRename = true, canRemove = true)

    private fun fake() = FakeDaemon { request ->
        when {
            "\"op\":\"name\"" in request -> listOf("""{"reply":"done","message":"Quiet Heron"}""")
            "\"op\":\"rename\"" in request -> listOf("""{"reply":"done","message":"Quiet Heron is now Studio"}""")
            "\"deviceRename\"" in request -> listOf("""{"reply":"done","message":"renamed"}""")
            "\"deviceUnpair\"" in request -> listOf("""{"reply":"error","message":"no such device"}""")
            "\"op\":\"pair\"" in request -> listOf(
                """{"reply":"pairingOpen","code":"c0de","url":"otto://pair?code=c0de&kid=k1d","expiresAt":1793000600000,"kid":"k1d"}""",
                """{"reply":"paired","device":"d9","ownerChanged":false}""",
            )
            else -> listOf("""{"reply":"error","message":"unknown variant"}""")
        }
    }

    @Test
    fun `the daemon's name is read and a new one reaches the daemon`() = runBlocking {
        val fake = fake()
        val model = DeviceModel(fake.daemon())
        assertEquals("Quiet Heron", model.thisName())
        assertEquals(Outcome.Done, model.rename(computer, "  Studio  "))
        assertTrue(fake.sent().any { """"op":"rename"""" in it && """"name":"Studio"""" in it })
    }

    @Test
    fun `a phone is renamed with the signed command's device id`() = runBlocking {
        val fake = fake()
        assertEquals(Outcome.Done, DeviceModel(fake.daemon()).rename(phone, "Hall phone"))
        val sent = fake.sent().single()
        assertTrue(""""name":"deviceRename"""" in sent && """"deviceId":"d1"""" in sent && """"name":"Hall phone"""" in sent, sent)
    }

    @Test
    fun `a name over 40 characters never reaches the daemon`() = runBlocking {
        val fake = fake()
        val outcome = DeviceModel(fake.daemon()).rename(computer, "x".repeat(41))
        assertIs<Outcome.Failed>(outcome)
        assertTrue(fake.sent().isEmpty())
    }

    @Test
    fun `a refusal is the outcome and a missing daemon has no name`() = runBlocking {
        assertEquals(Outcome.Failed("no such device"), DeviceModel(fake().daemon()).remove(phone))
        assertNull(DeviceModel(Daemon(java.io.File("/nonexistent/d.sock"))).thisName())
    }

    @Test
    fun `a pairing opens with the QR's address and ends paired`() = runBlocking {
        val events = DeviceModel(fake().daemon()).pair().toList()
        assertEquals(PairEvent.Open("c0de", "otto://pair?code=c0de&kid=k1d", 1793000600000), events[0])
        assertEquals(PairEvent.Paired("d9"), events[1])
    }
}
