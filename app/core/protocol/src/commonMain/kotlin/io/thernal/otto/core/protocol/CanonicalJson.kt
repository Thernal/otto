package io.thernal.otto.core.protocol

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * RFC 8785 for the values the protocol signs: keys in UTF-16 order — a Kotlin string's own — and no whitespace;
 * strings escaped as kotlinx writes them, which is RFC 8785's escaping, and whole numbers as they are.
 */
fun JsonElement.toCanonicalJson(): String {
    return when (this) {
        is JsonObject ->
            entries
                .sortedBy { (key, _) -> key }
                .joinToString(separator = ",", prefix = "{", postfix = "}") { (key, value) ->
                    JsonPrimitive(key).toString() + ":" + value.toCanonicalJson()
                }

        is JsonArray -> joinToString(separator = ",", prefix = "[", postfix = "]") { item -> item.toCanonicalJson() }

        is JsonPrimitive -> toString()
    }
}
