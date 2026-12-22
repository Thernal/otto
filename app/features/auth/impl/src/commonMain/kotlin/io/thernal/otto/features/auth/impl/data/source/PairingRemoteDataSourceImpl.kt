package io.thernal.otto.features.auth.impl.data.source

import io.thernal.otto.features.auth.impl.data.model.PairingClaimRequestDto
import io.thernal.otto.core.firebase.database.api.data.DatabaseException
import io.thernal.otto.core.firebase.database.api.data.RealtimeDatabase
import io.thernal.otto.core.protocol.PairingDto
import io.thernal.otto.core.protocol.ProtocolJson
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.coroutines.flow.map

class PairingRemoteDataSourceImpl(
    private val realtimeDatabase: RealtimeDatabase,
) : PairingRemoteDataSource {
    override fun newDeviceId(): String {
        return realtimeDatabase.newKey()
    }

    override suspend fun takenNames(): List<String> {
        return listOf("macs", "devices").flatMap { node -> namesUnder(node = node) }
    }

    private suspend fun namesUnder(node: String): List<String> {
        val children = try {
            realtimeDatabase.get(path = node)
        } catch (
            // The rules may refuse the read: then no name is taken as far as the phone can tell.
            @Suppress("SwallowedException") refused: DatabaseException,
        ) {
            null
        }
        return (children as? JsonObject).orEmpty().values.mapNotNull { child ->
            ((child as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull
        }
    }

    override suspend fun claim(
        node: String,
        claim: PairingClaimRequestDto,
    ) {
        realtimeDatabase.set(
            path = "pairing/$node/claim",
            value = ProtocolJson.encodeToJsonElement(serializer = PairingClaimRequestDto.serializer(), value = claim),
        )
    }

    override fun pairing(node: String): Flow<PairingDto?> {
        return realtimeDatabase.observe(path = "pairing/$node").map { pairing ->
            pairing?.let { element ->
                ProtocolJson.decodeFromJsonElement(deserializer = PairingDto.serializer(), element = element)
            }
        }
    }
}
