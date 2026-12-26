package io.thernal.otto.features.people.impl.data.mapper

import io.thernal.otto.core.protocol.toCanonicalJson
import io.thernal.otto.features.people.api.domain.model.PersonRequest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.ByteString.Companion.encodeUtf8

/**
 * What the owner allows, by its SHA-256: the command, its words and every value as they were shown. The computer
 * compares it with the request it verified, so one changed on its way to the phone is not allowed.
 */
internal fun PersonRequest.toDigest(): String {
    val shown = JsonObject(
        mapOf(
            "command" to JsonPrimitive(command),
            "params" to JsonObject(params.mapValues { (_, value) -> JsonPrimitive(value) }),
            "words" to JsonPrimitive(words),
        ),
    )
    return shown.toCanonicalJson().encodeUtf8().sha256().base64Url().trimEnd('=')
}
