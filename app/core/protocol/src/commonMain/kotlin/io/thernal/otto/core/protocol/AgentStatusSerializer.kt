package io.thernal.otto.core.protocol

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** A status a newer daemon writes must not drop the whole node: it decodes as [AgentStatus.Idle]. */
object AgentStatusSerializer : KSerializer<AgentStatus> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(
        serialName = "io.thernal.otto.core.protocol.AgentStatus",
        kind = PrimitiveKind.STRING,
    )

    override fun serialize(
        encoder: Encoder,
        value: AgentStatus,
    ) {
        encoder.encodeString(value.wire)
    }

    override fun deserialize(decoder: Decoder): AgentStatus {
        val wire = decoder.decodeString()
        return AgentStatus.entries.firstOrNull { state -> state.wire == wire } ?: AgentStatus.Idle
    }
}
