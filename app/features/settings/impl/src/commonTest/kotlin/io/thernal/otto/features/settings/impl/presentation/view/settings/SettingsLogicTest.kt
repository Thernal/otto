package io.thernal.otto.features.settings.impl.presentation.view.settings

import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_add_desktop_done
import otto.features.settings.impl.generated.resources.settings_add_desktop_failed
import otto.features.settings.impl.generated.resources.settings_add_desktop_invalid
import otto.features.settings.impl.generated.resources.settings_add_desktop_stale
import otto.features.settings.impl.generated.resources.settings_name_invalid
import otto.features.settings.impl.generated.resources.settings_remove_failed
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode
import dev.mokkery.verifySuspend
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.storage.api.data.SoundInput
import io.thernal.otto.core.storage.api.data.SoundPreferences
import io.thernal.otto.core.storage.api.data.SoundSettings
import io.thernal.otto.core.storage.api.data.ThemeMode
import io.thernal.otto.core.storage.api.data.ThemePreferences
import io.thernal.otto.core.storage.api.data.ThemeSettings
import io.thernal.otto.core.testing.storeTest
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.settings.impl.domain.model.DesktopLink
import io.thernal.otto.features.settings.impl.domain.model.Device
import io.thernal.otto.features.settings.impl.domain.model.DeviceKind
import io.thernal.otto.features.settings.impl.domain.model.DevicePlatform
import io.thernal.otto.features.settings.impl.domain.repository.DeviceRepository
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsEffect
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsIntent
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsState
import io.thernal.otto.features.settings.impl.presentation.view.settings.mapper.seen
import io.thernal.otto.features.settings.impl.presentation.view.settings.mapper.toDeviceItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceSeen
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.RenameDraft
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant

class SettingsLogicTest {
    private val now = Instant.fromEpochMilliseconds(NOW)
    private val computer = device("m1", DeviceKind.Computer, "Quiet Heron", seen = NOW - 3_600_000)
    private val onlineComputer = device("m2", DeviceKind.Computer, "Loft", seen = NOW - 60_000)
    private val phone = device("p1", DeviceKind.Phone, "Pixel", seen = NOW, isThisPhone = true)
    private val otherPhone = device("p2", DeviceKind.Phone, "Desk", seen = NOW - 86_400_000)

    private val theme = mock<ThemePreferences> {
        every { observe() } returns flowOf(ThemeSettings())
        everySuspend { setMode(any()) } returns Unit
        everySuspend { setAccentHue(any()) } returns Unit
    }
    private val sound = mock<SoundPreferences> {
        every { observe() } returns flowOf(SoundSettings())
        everySuspend { setInput(any()) } returns Unit
        everySuspend { setLanguage(any()) } returns Unit
        everySuspend { setVoice(any()) } returns Unit
    }
    private val devices = mock<DeviceRepository> {
        every { devices() } returns flowOf(listOf(computer, onlineComputer, phone, otherPhone))
        everySuspend { rename(any(), any()) } returns Unit
        everySuspend { remove(any()) } returns Unit
        everySuspend { addDesktop(any()) } returns Unit
    }
    private val auth = mock<AuthSharedRepository> { everySuspend { signOut() } returns Unit }

    private fun device(
        id: String,
        kind: DeviceKind,
        name: String,
        seen: Long,
        isThisPhone: Boolean = false,
    ): Device {
        return Device(
            id = id,
            kind = kind,
            name = name,
            platform = DevicePlatform.Linux,
            detail = null,
            lastSeenAtMillis = seen,
            isThisPhone = isThisPhone,
        )
    }

    private fun logic(): SettingsLogic {
        return SettingsLogic(
            themePreferences = theme,
            soundPreferences = sound,
            deviceRepository = devices,
            authSharedRepository = auth,
            clock = object : Clock {
                override fun now(): Instant = now
            },
            ticks = flowOf(now),
        )
    }

    private fun loaded(): SettingsState {
        return SettingsState(
            devices = listOf(computer, onlineComputer, phone, otherPhone)
                .map { device -> device.toDeviceItem(now) }
                .toImmutableList(),
        )
    }

    @Test
    fun `the stored choices and the devices are read when the screen starts`() = runTest {
        storeTest(SettingsState(), logic()) {
            skipAll()
            assertEquals(ThemeSettings(), state.theme)
            assertEquals(SoundSettings(), state.sound)
            assertEquals(listOf("m1", "m2", "p1", "p2"), state.devices.map { it.device.id })
            assertEquals(DeviceSeen.Online, state.devices.first { it.device.id == "m2" }.seen)
        }
    }

    @Test
    fun `each choice goes to its store`() = runTest {
        storeTest(loaded(), logic(), start = false) {
            send(
                SettingsIntent.SetMode(ThemeMode.Dark),
                SettingsIntent.SetAccent(255),
                SettingsIntent.SetInput(SoundInput.Recording),
                SettingsIntent.SetLanguage("en-US"),
                SettingsIntent.SetVoice("az-AZ-BanuNeural"),
            )
        }
        verifySuspend { theme.setMode(ThemeMode.Dark) }
        verifySuspend { theme.setAccentHue(255) }
        verifySuspend { sound.setInput(SoundInput.Recording) }
        verifySuspend { sound.setLanguage("en-US") }
        verifySuspend { sound.setVoice("az-AZ-BanuNeural") }
    }

    @Test
    fun `a name of 41 characters is refused in the field`() = runTest {
        storeTest(loaded().copy(rename = RenameDraft(deviceId = "p1", text = "Pixel")), logic(), start = false) {
            send(SettingsIntent.ChangeName("a".repeat(41)))
            expectState { copy(rename = rename?.copy(error = Res.string.settings_name_invalid.ui())) }
        }
        verifySuspend(VerifyMode.not) { devices.rename(any(), any()) }
    }

    @Test
    fun `a trimmed valid name renames the device`() = runTest {
        storeTest(loaded().copy(rename = RenameDraft(deviceId = "m1", text = "  Workshop ")), logic(), start = false) {
            send(SettingsIntent.SubmitName)
            expectState { copy(rename = null) }
        }
        verifySuspend { devices.rename(computer, "Workshop") }
    }

    @Test
    fun `an empty name is refused`() = runTest {
        storeTest(loaded().copy(rename = RenameDraft(deviceId = "m1", text = "  ")), logic(), start = false) {
            send(SettingsIntent.SubmitName)
            expectState { copy(rename = rename?.copy(error = Res.string.settings_name_invalid.ui())) }
        }
        verifySuspend(VerifyMode.not) { devices.rename(any(), any()) }
    }

    @Test
    fun `only a phone other than this one and a computer that is not online can be removed`() {
        val items = listOf(computer, onlineComputer, phone, otherPhone)
            .associate { device -> device.id to device.toDeviceItem(now).canRemove }

        assertEquals(mapOf("m1" to true, "m2" to false, "p1" to false, "p2" to true), items)
    }

    @Test
    fun `removing asks first and a failure is told`() = runTest {
        everySuspend { devices.remove(any()) } throws Failure(message = "no computer online")

        storeTest(loaded(), logic(), start = false) {
            send(SettingsIntent.AskRemove("p2"))
            expectState { copy(removal = devices.first { it.device.id == "p2" }) }
            send(SettingsIntent.ConfirmRemove)
            expectState { copy(removal = null) }
            expectEffect(SettingsEffect.Message(text = Res.string.settings_remove_failed.ui(), isError = true))
        }
    }

    @Test
    fun `this phone cannot be asked about for removal`() = runTest {
        storeTest(loaded(), logic(), start = false) {
            send(SettingsIntent.AskRemove("p1"))
            assertEquals(null, state.removal)
        }
    }

    @Test
    fun `a desktop's QR asks the owner to confirm before anything is sent`() = runTest {
        storeTest(loaded(), logic(), start = false) {
            send(SettingsIntent.ReadAddLink(addLink()))
            expectEffect(SettingsEffect.ConfirmAddDesktop(link = DesktopLink("desk-1", KEY, "Studio")))
        }
        verifySuspend(VerifyMode.not) { devices.addDesktop(any()) }
    }

    @Test
    fun `a malformed or stale QR is refused with a message`() = runTest {
        storeTest(loaded(), logic(), start = false) {
            send(SettingsIntent.ReadAddLink("otto://add?device=desk-1"))
            expectEffect(SettingsEffect.Message(text = Res.string.settings_add_desktop_invalid.ui(), isError = true))
            send(SettingsIntent.ReadAddLink(addLink(expires = NOW - 1)))
            expectEffect(SettingsEffect.Message(text = Res.string.settings_add_desktop_stale.ui(), isError = true))
        }
        verifySuspend(VerifyMode.not) { devices.addDesktop(any()) }
    }

    @Test
    fun `a confirmed desktop is added and said so`() = runTest {
        val link = DesktopLink("desk-1", KEY, "Studio")
        storeTest(loaded(), logic(), start = false) {
            send(SettingsIntent.AddDesktop(link))
            expectEffect(
                SettingsEffect.Message(text = Res.string.settings_add_desktop_done.ui("Studio"), isError = false),
            )
        }
        verifySuspend { devices.addDesktop(link) }
    }

    @Test
    fun `a desktop no computer would add is reported`() = runTest {
        everySuspend { devices.addDesktop(any()) } throws Failure(message = "refused")
        storeTest(loaded(), logic(), start = false) {
            send(SettingsIntent.AddDesktop(DesktopLink("desk-1", KEY, "Studio")))
            expectEffect(SettingsEffect.Message(text = Res.string.settings_add_desktop_failed.ui(), isError = true))
        }
    }

    @Test
    fun `signing out goes through the auth repository`() = runTest {
        storeTest(loaded(), logic(), start = false) { send(SettingsIntent.SignOut) }
        verifySuspend { auth.signOut() }
    }

    @Test
    fun `a device is online within 11 minutes then older by the minute the hour and the day`() {
        assertEquals(DeviceSeen.Online, seen(NOW - 10 * 60_000, now))
        assertEquals(DeviceSeen.Minutes(12), seen(NOW - 12 * 60_000, now))
        assertEquals(DeviceSeen.Hours(3), seen(NOW - 3 * 3_600_000, now))
        assertEquals(DeviceSeen.Days(2), seen(NOW - 2 * 86_400_000, now))
    }
}

private const val NOW = 1_793_000_000_000L

private fun addLink(expires: Long = NOW + 60_000): String {
    return "otto://add?device=desk-1&key=$KEY&name=Studio&platform=desktop&exp=$expires"
}

private const val KEY =
    "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEnVQ9Zl3r1bYkq6Xw2c5mQeWq" +
        "S8aTn0Lh4u7yJdKp1NfRz3GcVxBo9tUiAhEsMjYlOwXk2Pq7DvFr6Cg=="
