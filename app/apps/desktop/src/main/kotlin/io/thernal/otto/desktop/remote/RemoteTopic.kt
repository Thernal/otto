package io.thernal.otto.desktop.remote

import io.thernal.otto.core.daemon.ItemKey
import io.thernal.otto.core.protocol.AssistantDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.toAssistants
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * One topic of `protocol/local.md`, read from its node of the database: [path] is the node, and [keying] says how its
 * children become items of the same (topic, macId, key) the daemon's `subscribe` sends, so the store cannot tell them apart.
 */
internal enum class RemoteTopic(
    val topic: String,
    val path: String,
    private val keying: Keying,
    /** A node the deployed rules may not open yet: refused, it reads as empty and the other topics go on. */
    val isOptional: Boolean = false,
) {
    Live("live", "live", Keying.MacThenKey),
    Asks("asks", "asks", Keying.ByChild),
    Assistant("assistant", "assistant", Keying.PerAssistant),
    Limits("limits", "limits", Keying.ByChildNoMac),
    Resources("resources", "resources", Keying.KeyIsMac),
    Macs("macs", "macs", Keying.KeyIsMac),
    Devices("devices", "devices", Keying.ByChildNoMac),
    Actions("actions", "actions", Keying.ByChild),
    Tasks("tasks", "tasks", Keying.ByChildNoMac),
    Archive("archive", "archive", Keying.MacThenKey),
    Load("load", "load", Keying.KeyIsMac, isOptional = true),
    Events("events", "events", Keying.KeyIsMac, isOptional = true),
    Agreements("agreements", "agreements", Keying.ByChildNoMac, isOptional = true),
    ;

    /** The items of [root], the whole node. */
    fun items(root: JsonElement?): Map<ItemKey, JsonElement> {
        val node = root as? JsonObject ?: return emptyMap()
        return when (keying) {
            Keying.PerAssistant -> node.toAssistants().associate { otto ->
                ItemKey(topic, otto.macId, "assistant") to
                    ProtocolJson.encodeToJsonElement(AssistantDto.serializer(), otto)
            }
            Keying.MacThenKey -> buildMap {
                node.forEach { (macId, sessions) ->
                    (sessions as? JsonObject)?.forEach { (key, value) -> put(ItemKey(topic, macId, key), value) }
                }
            }
            Keying.KeyIsMac -> node.entries.associate { (key, value) -> ItemKey(topic, key, key) to value }
            Keying.ByChild -> node.entries.associate { (key, value) -> ItemKey(topic, value.owner(), key) to value }
            Keying.ByChildNoMac -> node.entries.associate { (key, value) -> ItemKey(topic, null, key) to value }
        }
    }

    private enum class Keying { MacThenKey, ByChild, ByChildNoMac, KeyIsMac, PerAssistant }
}

private fun JsonElement.owner(): String? = text("macId")
