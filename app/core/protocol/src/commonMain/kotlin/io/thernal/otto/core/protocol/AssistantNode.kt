package io.thernal.otto.core.protocol

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * The Ottos the whole `/assistant` node names: a child for each computer that has one; the node's own fields, which a
 * daemon older than that writes alone, only for a computer with no child.
 */
fun JsonElement?.toAssistants(): List<AssistantDto> {
    val node = this as? JsonObject ?: return emptyList()
    val children = node.values.mapNotNull { child -> (child as? JsonObject)?.toAssistantOrNull() }
    val own = node.toAssistantOrNull()
    return if (own != null && children.none { child -> child.macId == own.macId }) {
        children + own
    } else {
        children
    }
}

private fun JsonObject.toAssistantOrNull(): AssistantDto? {
    return try {
        ProtocolJson.decodeFromJsonElement(deserializer = AssistantDto.serializer(), element = this)
    } catch (@Suppress("SwallowedException") unreadable: SerializationException) {
        null
    }
}
