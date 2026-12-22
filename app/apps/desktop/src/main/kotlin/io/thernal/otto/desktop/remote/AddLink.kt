package io.thernal.otto.desktop.remote

import java.net.URLEncoder
import java.security.SecureRandom

/** The id this desktop gives itself as a device: 16 letters and digits, valid as a database key. */
fun newDeviceId(random: SecureRandom = SecureRandom()): String =
    buildString { repeat(DEVICE_ID_LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

/**
 * The text of the QR a phone scans in Settings → Devices → Add a device: `otto://add?device=…&key=…&name=…&platform=desktop`,
 * and `exp` (epoch milliseconds) after which the phone calls it stale. A base64 key keeps its `+`, `/` and `=`: the
 * phone's parser decodes only `%XX`.
 */
fun addLink(deviceId: String, publicKey: String, name: String, expiresAt: Long): String =
    "otto://add?device=${deviceId.escaped()}&key=${publicKey.escaped()}&name=${name.escaped()}&platform=desktop&exp=$expiresAt"

private fun String.escaped(): String = URLEncoder.encode(this, Charsets.UTF_8).replace("+", "%20").replace("%2B", "+").replace("%2F", "/")

private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
private const val DEVICE_ID_LENGTH = 16
