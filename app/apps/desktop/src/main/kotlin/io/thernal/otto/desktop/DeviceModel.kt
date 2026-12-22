package io.thernal.otto.desktop

import io.thernal.otto.core.daemon.CommandResult
import io.thernal.otto.core.daemon.Daemon
import io.thernal.otto.core.daemon.PairEvent
import io.thernal.otto.core.protocol.DeviceNames
import io.thernal.otto.desktop.desk.DeskDevice
import io.thernal.otto.desktop.desk.DeskDeviceKind
import kotlinx.coroutines.flow.Flow

/**
 * What Settings → Devices and the first open do through the daemon: name this computer, rename a phone, remove a
 * device, open a pairing. Every call says how it ended; a name that breaks the protocol's rules never leaves the app.
 */
class DeviceModel(private val daemon: Daemon = Daemon()) {
    /** This computer's name as the daemon keeps it; `null` where the daemon does not answer. */
    suspend fun thisName(): String? = runCatching { daemon.name() }.getOrNull()

    /** Gives [device] the name [name]: this computer through its daemon's `rename`, a phone through `deviceRename`. */
    suspend fun rename(device: DeskDevice, name: String): Outcome {
        val valid = DeviceNames.valid(name) ?: return Outcome.Failed("A name is 1 to ${DeviceNames.MAX_LENGTH} characters, no control characters")
        return when (device.kind) {
            DeskDeviceKind.Computer -> renameThis(valid)
            DeskDeviceKind.Phone -> command("deviceRename", mapOf("deviceId" to device.id, "name" to valid))
        }
    }

    /** Names this computer [name]. */
    suspend fun renameThis(name: String): Outcome {
        val valid = DeviceNames.valid(name) ?: return Outcome.Failed("A name is 1 to ${DeviceNames.MAX_LENGTH} characters, no control characters")
        return runCatching { daemon.rename(valid) }.fold(
            onSuccess = { Outcome.Done },
            onFailure = { Outcome.Failed(it.message.orEmpty()) },
        )
    }

    /** Removes [device]: a phone is unpaired, a computer (one that is not this one and not online) is forgotten. */
    suspend fun remove(device: DeskDevice): Outcome = when (device.kind) {
        DeskDeviceKind.Phone -> command("deviceUnpair", mapOf("deviceId" to device.id))
        DeskDeviceKind.Computer -> command("deviceForget", mapOf("macId" to device.id))
    }

    /** A pairing for a phone to claim: its code, then how it ended. */
    fun pair(): Flow<PairEvent> = daemon.pair()

    private suspend fun command(name: String, args: Map<String, String>): Outcome = when (val result = daemon.command(name, args)) {
        is CommandResult.Done -> Outcome.Done
        is CommandResult.Failed -> Outcome.Failed(result.reason)
    }
}
