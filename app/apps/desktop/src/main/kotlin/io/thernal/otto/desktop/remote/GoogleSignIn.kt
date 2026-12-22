package io.thernal.otto.desktop.remote

import com.sun.net.httpserver.HttpServer
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.minutes

/**
 * Google's OAuth for an installed app: the system browser opens Google's page, which sends the owner back to a server
 * on 127.0.0.1 here, one random port, for one request (PKCE, so the code is useless to anything else). [signIn] answers
 * the Google ID token; [openBrowser] is how the page is shown (a test opens none).
 */
class GoogleSignIn(
    private val config: RemoteConfig,
    private val openBrowser: (String) -> Unit = ::browse,
) {
    /** The Google ID token of the owner who signs in; fails when they refuse or take over 5 minutes. */
    suspend fun signIn(): String {
        val verifier = random()
        val state = random()
        val code = CompletableDeferred<String>()
        val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/") { exchange ->
            val query = exchange.requestURI.rawQuery.orEmpty().split('&').mapNotNull {
                it.split('=', limit = 2).takeIf { pair -> pair.size == 2 }?.let { pair -> pair[0] to java.net.URLDecoder.decode(pair[1], Charsets.UTF_8) }
            }.toMap()
            val ok = query["state"] == state && query["code"] != null
            val page = (if (ok) "You are signed in. You can close this tab and go back to Otto." else "Sign-in failed. Go back to Otto and try again.").toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/plain; charset=utf-8")
            exchange.sendResponseHeaders(if (ok) 200 else 400, page.size.toLong())
            exchange.responseBody.use { it.write(page) }
            if (ok) code.complete(query.getValue("code")) else code.completeExceptionally(IllegalStateException(query["error"] ?: "sign-in refused"))
        }
        server.start()
        try {
            val redirect = "http://127.0.0.1:${server.address.port}"
            openBrowser(
                "${config.googleAuthUrl}?client_id=${config.oauthClientId.urlEncoded()}&redirect_uri=${redirect.urlEncoded()}" +
                    "&response_type=code&scope=${"openid email profile".urlEncoded()}&state=$state" +
                    "&code_challenge=${challenge(verifier)}&code_challenge_method=S256&prompt=select_account",
            )
            val granted = withTimeout(TIMEOUT) { code.await() }
            val form = buildString {
                append("grant_type=authorization_code&code=${granted.urlEncoded()}&redirect_uri=${redirect.urlEncoded()}")
                append("&client_id=${config.oauthClientId.urlEncoded()}&code_verifier=$verifier")
                config.oauthClientSecret?.let { append("&client_secret=${it.urlEncoded()}") }
            }
            val reply = send("POST", config.googleTokenUrl, form, "application/x-www-form-urlencoded").asObject()
            return reply.text("id_token") ?: error("Google sent no ID token")
        } finally {
            server.stop(0)
        }
    }

    private fun random(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(BYTES).also(SecureRandom()::nextBytes))

    private fun challenge(verifier: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
}

private fun browse(url: String) {
    java.awt.Desktop.getDesktop().browse(java.net.URI.create(url))
}

private val TIMEOUT = 5.minutes
private const val BYTES = 32
