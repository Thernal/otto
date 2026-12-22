package io.thernal.otto.features.commands.impl.data.mapper

import io.thernal.otto.core.protocol.CommandDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.toCanonicalJson
import kotlinx.serialization.json.JsonObject

/** What the device signs: the command without its signature as RFC 8785 JSON, `args` always in it. */
internal fun CommandDto.toSignedText(): String {
    val fields = ProtocolJson.encodeToJsonElement(serializer = CommandDto.serializer(), value = this) as JsonObject
    return JsonObject(fields - SIGNATURE + (ARGS to args)).toCanonicalJson()
}

private const val SIGNATURE = "signature"
private const val ARGS = "args"
