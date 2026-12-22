package io.thernal.otto.desktop.remote

import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** What a server answered with a status the caller did not want. */
class HttpFailure(val status: Int, message: String) : Exception(message)

/** The one HTTP client the remote mode shares: redirects followed (the database streams redirect), no real network in tests. */
internal val remoteHttp: HttpClient = HttpClient.newBuilder()
    .followRedirects(HttpClient.Redirect.NORMAL)
    .connectTimeout(Duration.ofSeconds(CONNECT_SECONDS))
    .build()

internal val remoteJson = Json { ignoreUnknownKeys = true }

/** A request to [url] with [method] and an optional [body]; the text of a 2xx answer, a [HttpFailure] otherwise. */
internal suspend fun send(method: String, url: String, body: String? = null, contentType: String = "application/json"): String =
    withContext(Dispatchers.IO) {
        val publisher = body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody()
        val request = HttpRequest.newBuilder(URI.create(url)).method(method, publisher).apply {
            if (body != null) header("Content-Type", contentType)
        }.timeout(Duration.ofSeconds(REQUEST_SECONDS)).build()
        val response = remoteHttp.send(request, HttpResponse.BodyHandlers.ofString())
        if (response.statusCode() !in OK) {
            throw HttpFailure(response.statusCode(), "HTTP ${response.statusCode()}: ${response.body().take(ERROR_TEXT)}")
        }
        response.body()
    }

internal fun String.asObject(): JsonObject = remoteJson.parseToJsonElement(this).jsonObject

internal fun JsonElement.text(key: String): String? = (this as? JsonObject)?.get(key)?.jsonPrimitive?.contentOrNull

private val OK = 200..299
private const val CONNECT_SECONDS = 10L
private const val REQUEST_SECONDS = 30L
private const val ERROR_TEXT = 200
