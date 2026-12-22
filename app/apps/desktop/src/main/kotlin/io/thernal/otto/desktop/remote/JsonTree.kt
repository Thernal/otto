package io.thernal.otto.desktop.remote

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * [this] with [value] at [path] (segments from the root): a `null` or an empty object removes it, and the objects
 * above an emptied one go with it, as the database keeps no empty node. A scalar in the way is replaced.
 */
internal fun JsonElement?.setAt(path: List<String>, value: JsonElement?): JsonElement? {
    val gone = value == null || value is JsonNull || (value is JsonObject && value.isEmpty())
    if (path.isEmpty()) {
        return if (gone) null else value
    }
    val children = (this as? JsonObject)?.toMutableMap() ?: mutableMapOf()
    val next = children[path.first()].setAt(path.drop(1), value)
    if (next == null) children.remove(path.first()) else children[path.first()] = next
    return if (children.isEmpty()) null else JsonObject(children)
}
