package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.core.protocol.AssistantState
import io.thernal.otto.core.protocol.ComputerPlatform
import io.thernal.otto.core.protocol.DeviceDto
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.core.protocol.Platform
import io.thernal.otto.desktop.board.Board
import io.thernal.otto.desktop.board.BoardState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class DeskDeviceMapperTest {
    private val now = Instant.fromEpochMilliseconds(1_793_000_000_000)

    private fun mac(name: String, platform: ComputerPlatform, seen: Instant) =
        MacDto(name = name, platform = platform, host = "box", aliases = emptyMap(), startedAt = 0, lastSeenAt = seen.toEpochMilliseconds())

    private fun phone(name: String, seen: Instant) = DeviceDto(
        name = name, model = "Pixel 9", platform = Platform.Android, fcmToken = "t", publicKey = "k", pairedAt = 0,
        lastSeenAt = seen.toEpochMilliseconds(),
    )

    private val state = BoardState(
        board = Board(
            macs = mapOf(
                "m1" to mac("Quiet Heron", ComputerPlatform.Linux, now - 1.minutes),
                "m2" to mac("Amber Fox", ComputerPlatform.Macos, now - 3.hours),
                "m3" to mac("Brave Lynx", ComputerPlatform.Windows, now - 2.minutes),
            ),
            devices = mapOf("d1" to phone("Kitchen phone", now - 4.hours)),
            assistants = mapOf("m2" to AssistantDto(macId = "m2", mac = "Amber Fox", alias = "personal", state = AssistantState.Idle, updatedAt = 0)),
        ),
        isConnected = true,
        macId = "m1",
    )

    @Test
    fun `this computer is first, then the others, then the phones`() {
        val devices = state.toDeskDevices(now)
        assertEquals(listOf("Quiet Heron", "Amber Fox", "Brave Lynx", "Kitchen phone"), devices.map { it.name })
        assertEquals("This computer", devices[0].mark)
        assertEquals("Otto runs here", devices[1].mark)
    }

    @Test
    fun `a computer says its test phone, or that none is connected`() {
        val withPhone = state.copy(
            board = state.board.copy(
                macs = state.board.macs + ("m3" to state.board.macs.getValue("m3").copy(testPhone = "Pixel 7a")),
            ),
        )
        val devices = withPhone.toDeskDevices(now).associateBy { it.name }
        assertEquals("Test phone: Pixel 7a", devices.getValue("Brave Lynx").note)
        assertEquals("No test phone connected", devices.getValue("Quiet Heron").note)
        assertEquals("No test phone connected", devices.getValue("Amber Fox").note)
        assertEquals(null, devices.getValue("Kitchen phone").note)
    }

    @Test
    fun `platform, host, model and last seen are said`() {
        val devices = state.toDeskDevices(now).associateBy { it.name }
        assertEquals("Linux · box", devices.getValue("Quiet Heron").detail)
        assertEquals("macOS · box", devices.getValue("Amber Fox").detail)
        assertEquals("Windows · box", devices.getValue("Brave Lynx").detail)
        assertEquals("Android · Pixel 9", devices.getValue("Kitchen phone").detail)
        assertEquals("3 h ago", devices.getValue("Amber Fox").status)
        assertEquals("online", devices.getValue("Brave Lynx").status)
    }

    @Test
    fun `this computer is renamed here, a phone through it, a computer removed only when not online and not this one`() {
        val devices = state.toDeskDevices(now).associateBy { it.name }
        assertTrue(devices.getValue("Quiet Heron").canRename)
        assertFalse(devices.getValue("Quiet Heron").canRemove)
        assertTrue(devices.getValue("Amber Fox").canRemove)
        assertFalse(devices.getValue("Brave Lynx").canRemove)
        assertTrue(devices.getValue("Kitchen phone").canRename && devices.getValue("Kitchen phone").canRemove)
    }

    @Test
    fun `no text of the settings says Mac`() {
        val rows = deskAboutSection(DeskState()).rows.flatMap { listOf(it.title, it.text) }
        val devices = state.toDeskDevices(now).flatMap { listOfNotNull(it.detail, it.status, it.mark) }
        assertTrue((rows + devices).none { Regex("\\bMac\\b").containsMatchIn(it) })
    }
}
