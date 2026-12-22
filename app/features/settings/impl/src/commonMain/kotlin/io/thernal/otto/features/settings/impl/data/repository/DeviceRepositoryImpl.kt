package io.thernal.otto.features.settings.impl.data.repository

import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.safeCall
import io.thernal.otto.core.protocol.MacDto
import io.thernal.otto.features.auth.api.domain.repository.AuthSharedRepository
import io.thernal.otto.features.commands.api.domain.model.CommandName
import io.thernal.otto.features.commands.api.domain.model.CommandOutcome
import io.thernal.otto.features.commands.api.domain.repository.CommandSharedRepository
import io.thernal.otto.features.otto.api.domain.repository.OttoSharedRepository
import io.thernal.otto.features.settings.impl.data.mapper.toDevice
import io.thernal.otto.features.settings.impl.data.source.DeviceRemoteDataSource
import io.thernal.otto.features.settings.impl.domain.model.DesktopLink
import io.thernal.otto.features.settings.impl.domain.model.Device
import io.thernal.otto.features.settings.impl.domain.model.DeviceKind
import io.thernal.otto.features.settings.impl.domain.repository.DeviceRepository
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

class DeviceRepositoryImpl(
    private val deviceRemoteDataSource: DeviceRemoteDataSource,
    private val commandSharedRepository: CommandSharedRepository,
    private val authSharedRepository: AuthSharedRepository,
    private val ottoSharedRepository: OttoSharedRepository,
    private val clock: Clock = Clock.System,
) : DeviceRepository {
    override fun devices(): Flow<List<Device>> {
        return combine(
            deviceRemoteDataSource.macs(),
            deviceRemoteDataSource.devices(),
            authSharedRepository.pairedDeviceId(),
            ottoSharedRepository.assistantMacIds(),
            ottoSharedRepository.localOttos(),
        ) { macs, phones, thisPhoneId, ottoMacIds, localOttos ->
            macs.map { (id, mac) ->
                mac.toDevice(id = id, isOttoHere = id in ottoMacIds, localOtto = localOttos[id])
            }.sortedBy(Device::name) +
                phones.map { (id, phone) -> phone.toDevice(id = id, isThisPhone = id == thisPhoneId) }
                    .sortedBy(Device::name)
        }
    }

    override suspend fun rename(
        device: Device,
        name: String,
    ) {
        when (device.kind) {
            DeviceKind.Computer -> expectDone(
                commandSharedRepository.run(
                    macId = device.id,
                    name = CommandName.DeviceRename,
                    args = mapOf(NAME to name),
                ),
            )

            DeviceKind.Phone -> deviceRemoteDataSource.renamePhone(deviceId = device.id, name = name)
        }
    }

    override suspend fun remove(device: Device) {
        val macs = deviceRemoteDataSource.macs().first()
        when (device.kind) {
            DeviceKind.Phone -> expectDone(
                commandSharedRepository.run(
                    macId = onlineMac(macs = macs, except = null),
                    name = CommandName.DeviceUnpair,
                    args = mapOf(DEVICE_ID to device.id),
                ),
            )

            // The computer that runs the command is never the one forgotten: the daemon refuses itself.
            DeviceKind.Computer -> expectDone(
                commandSharedRepository.run(
                    macId = onlineMac(macs = macs, except = device.id),
                    name = CommandName.DeviceForget,
                    args = mapOf(MAC_ID to device.id),
                ),
            )
        }
    }

    override suspend fun addDesktop(link: DesktopLink) {
        val macs = deviceRemoteDataSource.macs().first()
        val newest = onlineMac(macs = macs, except = null)
        expectDone(add(link = link, macId = newest))
        // Each computer obeys only what was added at itself; one off now, or one this phone is not paired at, does not.
        coroutineScope {
            onlineMacs(macs = macs, except = newest).keys.forEach { macId ->
                launch { safeCall { add(link = link, macId = macId) } }
            }
        }
    }

    private suspend fun add(
        link: DesktopLink,
        macId: String,
    ): CommandOutcome {
        return commandSharedRepository.run(
            macId = macId,
            name = CommandName.DeviceAdd,
            args = mapOf(
                DEVICE_ID to link.deviceId,
                PUBLIC_KEY to link.publicKey,
                NAME to link.name,
                PLATFORM to DESKTOP,
            ),
        )
    }

    /** The computer heard from most recently, within the time a daemon is taken as online. */
    private fun onlineMac(
        macs: Map<String, MacDto>,
        except: String?,
    ): String {
        return onlineMacs(macs = macs, except = except)
            .maxByOrNull { (_, mac) -> mac.lastSeenAt }
            ?.key
            ?: throw Failure(message = "No other computer is online to do it")
    }

    private fun onlineMacs(
        macs: Map<String, MacDto>,
        except: String?,
    ): Map<String, MacDto> {
        val since = (clock.now() - ONLINE).toEpochMilliseconds()
        return macs.filter { (id, mac) -> id != except && mac.lastSeenAt >= since }
    }

    private fun expectDone(outcome: CommandOutcome) {
        val error = when (outcome) {
            is CommandOutcome.Done -> return
            is CommandOutcome.Failed -> outcome.error
            is CommandOutcome.Rejected -> outcome.error
            CommandOutcome.Unanswered -> "The computer did not answer"
        }
        throw Failure(message = error)
    }
}

/** A daemon writes `lastSeenAt` every 5 minutes; one not heard from in 11 is offline (the protocol's own limit). */
internal val ONLINE = 11.minutes

private const val NAME = "name"
private const val DEVICE_ID = "deviceId"
private const val MAC_ID = "macId"
private const val PUBLIC_KEY = "publicKey"
private const val PLATFORM = "platform"
private const val DESKTOP = "desktop"
