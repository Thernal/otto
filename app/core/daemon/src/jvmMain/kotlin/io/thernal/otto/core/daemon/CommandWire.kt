package io.thernal.otto.core.daemon

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * The daemon's `command` op, as one JSON line each way: the names and arguments are the ones the phone's signed
 * `/commands` use.
 */
object CommandWire {
    /** What is shown when the daemon does not know the `command` op: it has to be restarted on the new build. */
    const val OLD_DAEMON = "Restart the Otto daemon to run commands from here"

    private const val UNKNOWN_OP = "unknown variant"

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The request line's object for command [name] with [args]; [attachments] — what the daemon's `upload` answered —
     * go as `send`'s `attachments`.
     */
    fun request(
        name: String,
        args: Map<String, String>,
        attachments: List<JsonObject> = emptyList(),
    ): JsonObject = buildJsonObject {
        put(key = "op", value = "command")
        put(key = "name", value = name)
        put(
            key = "args",
            element = buildJsonObject {
                args.forEach { (key, value) -> put(key = key, value = value) }
                if (attachments.isNotEmpty()) {
                    put(key = "attachments", element = JsonArray(attachments))
                }
            },
        )
    }

    /**
     * The result of the daemon's reply [line]. A daemon that does not know the op closes the connection without a
     * reply (or answers that the variant is unknown): both are [OLD_DAEMON].
     */
    fun result(line: String?): CommandResult {
        if (line == null) {
            return CommandResult.Failed(OLD_DAEMON)
        }
        val reply = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull()
            ?: return CommandResult.Failed("unexpected reply: $line")
        val message = (reply["message"] as? JsonPrimitive)?.content.orEmpty()
        return when ((reply["reply"] as? JsonPrimitive)?.content) {
            "done" -> CommandResult.Done(message)
            "error" -> CommandResult.Failed(message.takeUnless { UNKNOWN_OP in message } ?: OLD_DAEMON)
            else -> CommandResult.Failed("unexpected reply: $line")
        }
    }
}
