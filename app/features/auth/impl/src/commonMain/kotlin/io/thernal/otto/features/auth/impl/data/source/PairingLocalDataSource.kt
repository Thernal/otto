package io.thernal.otto.features.auth.impl.data.source

import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.storage.api.data.KeyValueStore
import io.thernal.otto.core.storage.api.data.booleanKey
import io.thernal.otto.core.storage.api.data.stringKey
import io.thernal.otto.features.auth.impl.data.model.MacPinDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer

/**
 * The device id, made once and kept; the user this phone is paired for; whether the notifications step was answered;
 * the keys pinned per Mac.
 */
class PairingLocalDataSource(
    private val keyValueStore: KeyValueStore,
) {
    suspend fun deviceId(newId: () -> String): String {
        val stored = keyValueStore.get(DeviceId)
        if (stored != null) {
            return stored
        }
        val id = newId()
        keyValueStore.set(key = DeviceId, value = id)
        return id
    }

    fun storedDeviceId(): Flow<String?> {
        return keyValueStore.observe(DeviceId)
    }

    fun pairedUserId(): Flow<String?> {
        return keyValueStore.observe(PairedUserId)
    }

    suspend fun setPairedUserId(userId: String) {
        keyValueStore.set(key = PairedUserId, value = userId)
    }

    suspend fun clearPairedUserId() {
        keyValueStore.remove(PairedUserId)
    }

    fun isNotifyAnswered(): Flow<Boolean> {
        return keyValueStore.observe(NotifyAnswered).map { answered -> answered == true }
    }

    suspend fun setNotifyAnswered() {
        keyValueStore.set(key = NotifyAnswered, value = true)
    }

    fun macPins(): Flow<Map<String, MacPinDto>> {
        return keyValueStore.observe(MacPins).map { json -> json.toPins() }
    }

    /** Replaces the pin of [macId]: a pairing at that Mac is the only way one changes. */
    suspend fun setMacPin(
        macId: String,
        pin: MacPinDto,
    ) {
        val pins = keyValueStore.get(MacPins).toPins() + (macId to pin)
        keyValueStore.set(key = MacPins, value = ProtocolJson.encodeToString(serializer = Pins, value = pins))
    }

    /** Pins that no longer read are none: that Mac's cards ask for pairing again. */
    private fun String?.toPins(): Map<String, MacPinDto> {
        val json = this ?: return emptyMap()
        return try {
            ProtocolJson.decodeFromString(deserializer = Pins, string = json)
        } catch (
            @Suppress("SwallowedException") unreadable: SerializationException,
        ) {
            emptyMap()
        }
    }
}

private val DeviceId = stringKey("auth_device_id")
private val PairedUserId = stringKey("auth_paired_user_id")
private val NotifyAnswered = booleanKey("auth_notify_answered")
private val MacPins = stringKey("auth_mac_pins")
private val Pins = MapSerializer(keySerializer = String.serializer(), valueSerializer = MacPinDto.serializer())
