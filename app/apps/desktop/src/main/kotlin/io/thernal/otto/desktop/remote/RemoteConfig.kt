package io.thernal.otto.desktop.remote

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Where the desktop reaches Firebase when no daemon runs on its computer. The endpoints default to Google's own; a
 * test points them at a local fake. [oauthClientId] is a Google "Desktop app" OAuth client of the owner's Firebase
 * project, [apiKey] and [databaseUrl] that project's public client values; the rules, not these, guard the data.
 */
data class RemoteConfig(
    val apiKey: String,
    val databaseUrl: String,
    val oauthClientId: String,
    val oauthClientSecret: String? = null,
    val identityUrl: String = "https://identitytoolkit.googleapis.com",
    val tokenUrl: String = "https://securetoken.googleapis.com",
    val googleAuthUrl: String = "https://accounts.google.com/o/oauth2/v2/auth",
    val googleTokenUrl: String = "https://oauth2.googleapis.com/token",
) {
    companion object {
        /** `~/.config/otto/desktop-remote.json`'s [file], or `null` while it names no whole project: remote mode is off. */
        fun load(file: File): RemoteConfig? {
            val fields = runCatching { Json.parseToJsonElement(file.readText()).jsonObject }.getOrNull() ?: return null
            val clientId = fields.text("oauthClientId") ?: return null
            return RemoteConfig(
                apiKey = fields.text("apiKey") ?: return null,
                databaseUrl = fields.text("databaseUrl")?.trimEnd('/') ?: return null,
                oauthClientId = clientId,
                oauthClientSecret = fields.text("oauthClientSecret"),
            )
        }

        private fun JsonObject.text(key: String): String? = get(key)?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
    }
}
