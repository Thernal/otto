package io.thernal.otto.desktop.remote

import java.net.URI
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/** One event of a Realtime Database stream, `path` as the server sends it (`/` or `/a/b`). */
sealed interface RtdbEvent {
    /** The node at [path] is now [data] (`null`: gone). */
    data class Put(val path: String, val data: JsonElement?) : RtdbEvent

    /** The children in [data] of [path] are now these. */
    data class Patch(val path: String, val data: JsonObject) : RtdbEvent

    /** Nothing changed; the server is there. */
    data object KeepAlive : RtdbEvent
}

/** The stream ended because the token is no longer good: ask for a fresh one and open it again. */
class RtdbAuthRevoked : Exception("the database revoked the token")

/** The Realtime Database over REST, as the signed-in owner: reads, writes and `text/event-stream` streams. */
class RtdbClient(private val baseUrl: String, private val token: suspend () -> String) {
    /** The node at [path], `null` when there is none. */
    suspend fun get(path: String): JsonElement? =
        send("GET", url(path)).let { remoteJson.parseToJsonElement(it) }.takeUnless { it is JsonNull }

    /** Writes [value] at [path]. */
    suspend fun put(path: String, value: JsonElement) {
        send("PUT", url(path), value.toString())
    }

    /** Removes the node at [path]. */
    suspend fun delete(path: String) {
        send("DELETE", url(path))
    }

    /** The events of [path]: first a `put` of `/` with all of it, then each change. Fails with [HttpFailure] (401 and 403: not allowed). */
    fun stream(path: String): Flow<RtdbEvent> = callbackFlow {
        val request = HttpRequest.newBuilder(URI.create(url(path))).header("Accept", "text/event-stream").GET().build()
        val response = remoteHttp.send(request, HttpResponse.BodyHandlers.ofInputStream())
        val input = response.body()
        if (response.statusCode() != HTTP_OK) {
            val text = input.use { it.readBytes().decodeToString().take(ERROR_TEXT) }
            close(HttpFailure(response.statusCode(), "HTTP ${response.statusCode()}: $text"))
        } else {
            launch(Dispatchers.IO) {
                val ended = runCatching {
                    var event = ""
                    input.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                        when {
                            line.startsWith("event:") -> event = line.removePrefix("event:").trim()
                            line.startsWith("data:") -> {
                                readEvent(event, line.removePrefix("data:").trim())?.let { trySend(it) }
                            }
                        }
                    }
                }.exceptionOrNull()
                close(ended.takeUnless { isClosedForSend })
            }
        }
        awaitClose { input.close() }
    }.flowOn(Dispatchers.IO)

    /** The event named [name] with [data], `null` for one this client has nothing to do with. Throws when the token is revoked. */
    private fun readEvent(name: String, data: String): RtdbEvent? = when (name) {
        "put" -> remoteJson.parseToJsonElement(data).let { RtdbEvent.Put(it.text("path").orEmpty(), (it as JsonObject)["data"]?.takeUnless { v -> v is JsonNull }) }
        "patch" -> remoteJson.parseToJsonElement(data).let { RtdbEvent.Patch(it.text("path").orEmpty(), (it as JsonObject)["data"] as? JsonObject ?: JsonObject(emptyMap())) }
        "keep-alive" -> RtdbEvent.KeepAlive
        "auth_revoked" -> throw RtdbAuthRevoked()
        "cancel" -> throw HttpFailure(HTTP_DENIED, "the rules do not let this owner read it")
        else -> null
    }

    private suspend fun url(path: String): String {
        val clean = path.trim('/')
        return "${baseUrl.trimEnd('/')}/${if (clean.isEmpty()) "" else "$clean"}.json?auth=${token().urlEncoded()}"
    }
}

private const val HTTP_OK = 200
private const val ERROR_TEXT = 200
private const val HTTP_DENIED = 403
