package io.thernal.otto.desktop.remote

import java.io.File
import java.net.URLEncoder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The owner's Firebase sign-in on this desktop: the Google ID token [GoogleSignIn] got, traded at Firebase Auth REST
 * (`accounts:signInWithIdp`) for a Firebase ID token, which is refreshed with the refresh token kept in
 * `desktop-session.json` under [folder] (owner-readable only). [token] is always a live one.
 */
class FirebaseSession(
    private val config: RemoteConfig,
    private val folder: File,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val file = File(folder, FILE)
    private val lock = Mutex()
    private var idToken: String? = null
    private var expiresAt = 0L
    private var refreshToken: String? = readRefresh()
    private val signedIn = MutableStateFlow(refreshToken != null)

    /** Whether a sign-in is kept. */
    val isSignedIn: StateFlow<Boolean> = signedIn.asStateFlow()

    /** Trades Google's [googleIdToken] for this session. */
    suspend fun signIn(googleIdToken: String) {
        val request = buildJsonObject {
            put("postBody", "id_token=${googleIdToken.urlEncoded()}&providerId=google.com")
            put("requestUri", "http://localhost")
            put("returnIdpCredential", true)
            put("returnSecureToken", true)
        }
        val reply = send("POST", "${config.identityUrl}/v1/accounts:signInWithIdp?key=${config.apiKey.urlEncoded()}", request.toString()).asObject()
        lock.withLock { keep(reply.text("idToken"), reply.text("refreshToken"), reply.text("expiresIn")) }
    }

    /** A Firebase ID token valid for at least a minute; refreshed when it is not. Fails when nobody signed in. */
    suspend fun token(): String = lock.withLock {
        val held = idToken
        if (held != null && now() < expiresAt - SLACK_MS) {
            return held
        }
        val refresh = refreshToken ?: error("not signed in")
        val reply = try {
            send(
                "POST",
                "${config.tokenUrl}/v1/token?key=${config.apiKey.urlEncoded()}",
                "grant_type=refresh_token&refresh_token=${refresh.urlEncoded()}",
                "application/x-www-form-urlencoded",
            ).asObject()
        } catch (problem: HttpFailure) {
            // A refused refresh token is a sign-in that ended; a network failure is only a failure.
            if (problem.status in REFUSED) signOut()
            throw problem
        }
        keep(reply.text("id_token"), reply.text("refresh_token"), reply.text("expires_in"))
        idToken ?: error("no token")
    }

    /** Forgets the sign-in. */
    fun signOut() {
        idToken = null
        refreshToken = null
        file.delete()
        signedIn.value = false
    }

    private fun keep(id: String?, refresh: String?, expiresIn: String?) {
        idToken = id ?: error("Firebase sent no token")
        refreshToken = refresh ?: refreshToken
        expiresAt = now() + (expiresIn?.toLongOrNull() ?: DEFAULT_SECONDS) * MILLIS
        refreshToken?.let { token ->
            folder.mkdirs()
            runCatching {
                if (!file.exists()) {
                    java.nio.file.Files.createFile(
                        file.toPath(),
                        java.nio.file.attribute.PosixFilePermissions.asFileAttribute(
                            java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"),
                        ),
                    )
                }
            }
            file.writeText(buildJsonObject { put("refreshToken", JsonPrimitive(token)) }.toString())
        }
        signedIn.value = true
    }

    private fun readRefresh(): String? = runCatching { file.readText().asObject().text("refreshToken") }.getOrNull()
}

internal fun String.urlEncoded(): String = URLEncoder.encode(this, Charsets.UTF_8)

private const val FILE = "desktop-session.json"
private const val SLACK_MS = 60_000L
private const val MILLIS = 1_000L
private const val DEFAULT_SECONDS = 3_600L
private val REFUSED = setOf(400, 401)
