package io.thernal.otto.core.protocol

import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** A state a newer daemon writes must not drop the whole node: it decodes as [LiveState.Idle]. */
object LiveStateSerializer : KSerializer<LiveState> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(
        serialName = "io.thernal.otto.core.protocol.LiveState",
        kind = PrimitiveKind.STRING,
    )

    override fun serialize(
        encoder: Encoder,
        value: LiveState,
    ) {
        encoder.encodeString(value.wire)
    }

    override fun deserialize(decoder: Decoder): LiveState {
        val wire = decoder.decodeString()
        return LiveState.entries.firstOrNull { state -> state.wire == wire } ?: LiveState.Idle
    }
}
