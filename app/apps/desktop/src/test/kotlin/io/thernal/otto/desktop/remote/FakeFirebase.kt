package io.thernal.otto.desktop.remote

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Firebase on a loopback port: the sign-in endpoints, the database over REST and its event streams. The tree [root]
 * is the database; [set] changes it as another client would and tells every open stream.
 */
class FakeFirebase {
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val streams = CopyOnWriteArrayList<Pair<String, LinkedBlockingQueue<String>>>()
    private var tree: JsonElement? = null

    /** The requests that reached the server, `METHOD path` or `METHOD path body`. */
    val requests: MutableList<String> = CopyOnWriteArrayList()

    /** The tokens the database accepts in `?auth=`. */
    @Volatile var accepted: Set<String> = setOf("id-1")

    /** Whether `/live` and the rest answer 401, as rules that do not know this owner. */
    @Volatile var isDenied = false

    val url: String get() = "http://127.0.0.1:${server.address.port}"

    val config: RemoteConfig get() = RemoteConfig(
        apiKey = "key",
        databaseUrl = url,
        oauthClientId = "client",
        identityUrl = url,
        tokenUrl = url,
        googleAuthUrl = "$url/google/auth",
        googleTokenUrl = "$url/google/token",
    )

    init {
        server.createContext("/") { exchange -> runCatching { handle(exchange) }.onFailure { exchange.close() } }
        server.executor = java.util.concurrent.Executors.newCachedThreadPool { runnable -> Thread(runnable).apply { isDaemon = true } }
        server.start()
    }

    fun stop() {
        server.stop(0)
    }

    /** Sets the node at [path] to [value] (`null` removes it) and streams the change. */
    @Synchronized
    fun set(path: String, value: String?) {
        tree = tree.setAt(path.segments(), value?.let { Json.parseToJsonElement(it) })
        streams.forEach { (watched, queue) -> queue.put(put(watched)) }
    }

    /** The node at [path] now. */
    @Synchronized
    fun get(path: String): JsonElement? = path.segments().fold(tree) { node, key -> (node as? JsonObject)?.get(key) }

    /** How many event streams are open. */
    val openStreams: Int get() = streams.size

    private fun put(watched: String): String {
        val data = get(watched) ?: JsonNull
        return "event: put\ndata: ${buildJsonObject { put("path", "/"); put("data", data) }}\n\n"
    }

    private fun handle(exchange: HttpExchange) {
        val path = exchange.requestURI.path
        val query = exchange.requestURI.rawQuery.orEmpty()
        val body = exchange.requestBody.readBytes().decodeToString()
        requests += "${exchange.requestMethod} $path" + if (body.isNotEmpty()) " $body" else ""
        when {
            path == "/v1/accounts:signInWithIdp" -> reply(exchange, 200, """{"idToken":"id-1","refreshToken":"refresh-1","expiresIn":"3600"}""")
            path == "/v1/token" -> reply(exchange, 200, """{"id_token":"id-1","refresh_token":"refresh-1","expires_in":"3600"}""")
            path == "/google/token" -> reply(exchange, 200, """{"id_token":"google-id"}""")
            path.endsWith(".json") -> database(exchange, path.removeSuffix(".json"), query, body)
            else -> reply(exchange, 404, "")
        }
    }

    private fun database(exchange: HttpExchange, path: String, query: String, body: String) {
        val token = query.split('&').firstOrNull { it.startsWith("auth=") }?.removePrefix("auth=")
        if (token !in accepted || (isDenied && exchange.requestMethod == "GET")) {
            reply(exchange, 401, """{"error":"Permission denied"}""")
            return
        }
        when {
            exchange.requestMethod == "GET" && exchange.requestHeaders.getFirst("Accept") == "text/event-stream" -> stream(exchange, path)
            exchange.requestMethod == "GET" -> reply(exchange, 200, (get(path) ?: JsonNull).toString())
            exchange.requestMethod == "PUT" -> {
                set(path, body)
                reply(exchange, 200, body)
            }
            exchange.requestMethod == "DELETE" -> {
                set(path, null)
                reply(exchange, 200, "null")
            }
            else -> reply(exchange, 405, "")
        }
    }

    private fun stream(exchange: HttpExchange, path: String) {
        exchange.responseHeaders.add("Content-Type", "text/event-stream")
        exchange.sendResponseHeaders(200, 0)
        val queue = LinkedBlockingQueue<String>()
        val entry = path to queue
        synchronized(this) {
            streams += entry
            queue.put(put(path))
        }
        val out = exchange.responseBody
        try {
            while (true) {
                val next = queue.poll(KEEP_ALIVE_SECONDS, java.util.concurrent.TimeUnit.SECONDS) ?: "event: keep-alive\ndata: null\n\n"
                out.write(next.toByteArray())
                out.flush()
            }
        } catch (closed: java.io.IOException) {
            streams -= entry
            exchange.close()
        }
    }

    private fun reply(exchange: HttpExchange, status: Int, text: String) {
        val bytes = text.toByteArray()
        exchange.responseHeaders.add("Content-Type", "application/json")
        exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) exchange.responseBody.use { it.write(bytes) } else exchange.close()
    }

    private fun String.segments(): List<String> = trim('/').split('/').filter { it.isNotEmpty() }
}

private const val KEEP_ALIVE_SECONDS = 1L
