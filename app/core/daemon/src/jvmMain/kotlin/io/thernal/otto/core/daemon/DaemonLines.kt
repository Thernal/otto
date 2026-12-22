package io.thernal.otto.core.daemon

import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

/** The string at [key]; `null` when there is none. */
internal fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.contentOrNull

/** A `subscribe` line as an event; `null` for a line this app does not know (a newer daemon's). */
internal fun JsonObject.toLinkEvent(): LinkEvent? = runCatching {
    when (text("reply")) {
        "hello" -> LinkEvent.Hello(
            link = getValue("link").jsonPrimitive.int,
            run = text("run").orEmpty(),
            macId = text("macId").orEmpty(),
            name = text("name").orEmpty(),
        )

        "snapshot" -> LinkEvent.Snapshot(
            rev = getValue("rev").jsonPrimitive.long,
            items = getValue("items").jsonArray.map { it.jsonObject.toLinkItem() },
        )

        "change" -> LinkEvent.Change(rev = getValue("rev").jsonPrimitive.long, item = toLinkItem())

        "ping" -> LinkEvent.Ping(rev = getValue("rev").jsonPrimitive.long)

        else -> null
    }
}.getOrNull()

/** A `tab` line as an order; `null` for one this app does not know. */
internal fun JsonObject.toTabOrder(): TabOrder? = runCatching {
    TabOrder(
        id = getValue("id").jsonPrimitive.long,
        action = when (text("action")) {
            "focus" -> TabOrder.Action.Focus
            "close" -> TabOrder.Action.Close
            else -> return@runCatching null
        },
        macId = text("macId").orEmpty(),
        sessionId = text("sessionId").orEmpty(),
    )
}.getOrNull()

/** A `pair` line as an event; `null` for a line this app does not know. */
internal fun JsonObject.toPairEvent(): PairEvent? = runCatching {
    when (text("reply")) {
        "pairingOpen" -> PairEvent.Open(
            code = text("code").orEmpty(),
            url = getValue("url").jsonPrimitive.content,
            expiresAt = getValue("expiresAt").jsonPrimitive.long,
        )

        "paired" -> PairEvent.Paired(device = text("device").orEmpty())

        "rejected" -> PairEvent.Rejected(reason = text("reason").orEmpty())

        "expired" -> PairEvent.Expired

        else -> null
    }
}.getOrNull()

private fun JsonObject.toLinkItem(): LinkItem = LinkItem(
    id = ItemKey(topic = text("topic").orEmpty(), macId = text("macId"), key = text("key").orEmpty()),
    value = get("value")?.takeUnless { it is JsonNull },
    src = Src.Remote.takeIf { text("src") == "remote" } ?: Src.Local,
    at = get("at")?.jsonPrimitive?.long ?: 0,
)
