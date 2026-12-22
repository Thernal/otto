package io.thernal.otto.features.settings.impl.domain.repository

import io.thernal.otto.features.settings.impl.domain.model.DesktopLink
import io.thernal.otto.features.settings.impl.domain.model.Device
import kotlinx.coroutines.flow.Flow

/** The owner's computers and phones, and what can be done to one. */
interface DeviceRepository {
    /** Every computer, then every phone, now and on every change. */
    fun devices(): Flow<List<Device>>

    /**
     * Gives [device] the name [name] (valid by the protocol's rules): a computer is asked by the signed `deviceRename`
     * command, a phone is written under `/devices`. Throws a `Failure` when it was not done.
     */
    suspend fun rename(
        device: Device,
        name: String,
    )

    /**
     * Removes [device]: a phone by `deviceUnpair` and a computer by `deviceForget`, each sent to another computer that
     * is online. Throws a `Failure` when none is, or when the computer refuses.
     */
    suspend fun remove(device: Device)

    /**
     * Adds [link]'s desktop to the owner's devices by the signed `deviceAdd` command, sent to a computer that is
     * online. Throws a `Failure` when none is, or when the computer refuses.
     */
    suspend fun addDesktop(link: DesktopLink)
}
