package io.thernal.otto.features.settings.impl.presentation.view.settings

import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.presentation.api.logic.Logic
import io.thernal.otto.core.presentation.api.store.scope.StoreScope
import io.thernal.otto.core.presentation.api.store.scope.launch
import io.thernal.otto.core.presentation.api.store.scope.observe
import io.thernal.otto.core.presentation.api.store.scope.setState
import io.thernal.otto.core.presentation.api.string.ui
import io.thernal.otto.core.protocol.DeviceNames
import io.thernal.otto.core.storage.api.data.ThemePreferences
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.people.api.domain.model.Person
import io.thernal.otto.features.people.api.domain.repository.PeopleSharedRepository
import io.thernal.otto.features.settings.impl.domain.model.DesktopLink
import io.thernal.otto.features.settings.impl.domain.model.DesktopLinkReading
import io.thernal.otto.features.settings.impl.domain.model.Device
import io.thernal.otto.features.settings.impl.domain.model.DeviceKind
import io.thernal.otto.features.settings.impl.domain.parser.DesktopLinkParser
import io.thernal.otto.features.settings.impl.domain.repository.DeviceRepository
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsEffect
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsIntent
import io.thernal.otto.features.settings.impl.presentation.view.settings.contract.SettingsState
import io.thernal.otto.features.settings.impl.presentation.view.settings.mapper.toDeviceItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.DeviceItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.PersonItem
import io.thernal.otto.features.settings.impl.presentation.view.settings.model.RenameDraft
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import otto.features.settings.impl.generated.resources.Res
import otto.features.settings.impl.generated.resources.settings_add_desktop_done
import otto.features.settings.impl.generated.resources.settings_add_desktop_failed
import otto.features.settings.impl.generated.resources.settings_add_desktop_invalid
import otto.features.settings.impl.generated.resources.settings_add_desktop_stale
import otto.features.settings.impl.generated.resources.settings_name_invalid
import otto.features.settings.impl.generated.resources.settings_remove_failed
import otto.features.settings.impl.generated.resources.settings_rename_failed

/**
 * Appearance is stored on this phone and read back as it changes; Devices are the owner's computers and
 * phones as the database has them, their ages moving with [ticks]. A name over the limit is refused in the field.
 */
internal class SettingsLogic(
    private val themePreferences: ThemePreferences,
    private val deviceRepository: DeviceRepository,
    private val authSharedRepository: AuthSharedRepository,
    private val peopleSharedRepository: PeopleSharedRepository,
    private val clock: Clock = Clock.System,
    private val ticks: Flow<Instant> = ticks(clock = clock),
) : Logic<SettingsState, SettingsIntent, SettingsEffect> {
    private typealias Scope = StoreScope<SettingsState, SettingsEffect>

    override fun Scope.onStart() {
        observe(themePreferences.observe()) { theme -> setState { copy(theme = theme) } }
        observe(peopleSharedRepository.people()) { people -> setState { copy(people = people.toPersonItems()) } }
        observe(combine(deviceRepository.devices(), ticks, ::Pair)) { (devices, now) ->
            setState { copy(devices = devices.map { device -> device.toDeviceItem(now = now) }.toImmutableList()) }
        }
    }

    private fun List<Person>.toPersonItems(): ImmutableList<PersonItem> {
        return map { person ->
            PersonItem(id = person.id, name = person.name, isIn = person.isIn, always = person.always.size)
        }
            .toImmutableList()
    }

    override fun Scope.onIntent(intent: SettingsIntent) {
        when (intent) {
            is SettingsIntent.SetMode -> launch { themePreferences.setMode(intent.mode) }

            is SettingsIntent.StartRename -> startRename(deviceId = intent.deviceId)

            is SettingsIntent.ChangeName -> changeName(text = intent.text)

            SettingsIntent.SubmitName -> submitName()

            SettingsIntent.CancelRename -> setState { copy(rename = null) }

            is SettingsIntent.AskRemove -> setState {
                copy(removal = devices.firstOrNull { item -> item.device.id == intent.deviceId && item.canRemove })
            }

            SettingsIntent.ConfirmRemove -> confirmRemove()

            SettingsIntent.CancelRemove -> setState { copy(removal = null) }

            SettingsIntent.AddDevice -> emit(SettingsEffect.OpenPairing)

            is SettingsIntent.ReadAddLink -> readAddLink(text = intent.text)

            is SettingsIntent.AddDesktop -> addDesktop(link = intent.link)

            SettingsIntent.AskSignOut -> setState { copy(isLeaving = true) }

            SettingsIntent.CancelSignOut -> setState { copy(isLeaving = false) }

            SettingsIntent.SignOut -> {
                setState { copy(isLeaving = false) }
                launch { val _ = safeCall { authSharedRepository.signOut() } }
            }
        }
    }

    private fun Scope.readAddLink(text: String) {
        if (text.trim().startsWith(JOIN_LINK)) {
            emit(SettingsEffect.OpenJoin(link = text.trim()))
            return
        }
        when (val reading = DesktopLinkParser.read(text = text, nowMillis = clock.now().toEpochMilliseconds())) {
            is DesktopLinkReading.Valid -> emit(SettingsEffect.ConfirmAddDesktop(link = reading.link))

            DesktopLinkReading.Malformed -> emit(
                SettingsEffect.Message(text = Res.string.settings_add_desktop_invalid.ui(), isError = true),
            )

            DesktopLinkReading.Stale -> emit(
                SettingsEffect.Message(text = Res.string.settings_add_desktop_stale.ui(), isError = true),
            )
        }
    }

    private fun Scope.addDesktop(link: DesktopLink) {
        launch {
            safeCall { deviceRepository.addDesktop(link = link) }
                .onSuccess {
                    emit(
                        SettingsEffect.Message(
                            text = Res.string.settings_add_desktop_done.ui(link.name),
                            isError = false,
                        ),
                    )
                }
                .onFailure {
                    emit(SettingsEffect.Message(text = Res.string.settings_add_desktop_failed.ui(), isError = true))
                }
        }
    }

    private fun Scope.startRename(deviceId: String) {
        val device = state.devices.firstOrNull { item -> item.device.id == deviceId }?.device ?: return
        setState { copy(rename = RenameDraft(deviceId = device.id, text = device.name)) }
    }

    private fun Scope.changeName(text: String) {
        val draft = state.rename ?: return
        if (text.length > DeviceNames.MAX_LENGTH) {
            setState { copy(rename = draft.copy(error = Res.string.settings_name_invalid.ui())) }
        } else {
            setState { copy(rename = draft.copy(text = text, error = null)) }
        }
    }

    private fun Scope.submitName() {
        val draft = state.rename ?: return
        val device = state.devices.firstOrNull { item -> item.device.id == draft.deviceId }?.device ?: return
        val name = DeviceNames.valid(draft.text)
        if (name == null) {
            setState { copy(rename = draft.copy(error = Res.string.settings_name_invalid.ui())) }
            return
        }
        setState { copy(rename = null) }
        if (name == device.name) {
            return
        }
        launch {
            safeCall { deviceRepository.rename(device = device, name = name) }
                .onFailure {
                    emit(SettingsEffect.Message(text = Res.string.settings_rename_failed.ui(), isError = true))
                }
        }
    }

    private fun Scope.confirmRemove() {
        val item: DeviceItem = state.removal ?: return
        setState { copy(removal = null) }
        launch {
            safeCall { deviceRepository.remove(device = item.device) }
                .onFailure {
                    emit(SettingsEffect.Message(text = Res.string.settings_remove_failed.ui(), isError = true))
                }
        }
    }
}

private const val JOIN_LINK = "otto://join?"

/** Whether a row offers Remove: a phone other than this one, and a computer only when it is not online. */
internal fun Device.isRemovable(isOnline: Boolean): Boolean {
    return when (kind) {
        DeviceKind.Phone -> !isThisPhone
        DeviceKind.Computer -> !isOnline
    }
}

private fun ticks(clock: Clock): Flow<Instant> {
    return flow {
        while (true) {
            emit(clock.now())
            delay(TICK)
        }
    }
}

private val TICK = 30.seconds
