package io.thernal.otto.features.settings.impl.domain.parser

import io.thernal.otto.core.protocol.DeviceNames
import io.thernal.otto.features.settings.impl.domain.model.DesktopLink
import io.thernal.otto.features.settings.impl.domain.model.DesktopLinkReading

/**
 * Reads `otto://add?device=…&key=…&name=…&platform=desktop` (and an optional `exp`, epoch milliseconds, after
 * which the QR is stale). The checks are the daemon's own for `deviceAdd`, so a link it would refuse is refused here,
 * before the owner is asked anything.
 */
internal object DesktopLinkParser {
    fun read(
        text: String,
        nowMillis: Long,
    ): DesktopLinkReading {
        val trimmed = text.trim()
        val fields = trimmed.takeIf { it.startsWith(PREFIX) }?.let { parameters(query = it.removePrefix(PREFIX)) }
        val link = fields?.let(::linkOf)
        val expires = fields?.get(EXPIRES)?.let { value -> value.toLongOrNull() ?: NOT_A_NUMBER }
        return when {
            link == null || expires == NOT_A_NUMBER -> DesktopLinkReading.Malformed
            expires != null && expires < nowMillis -> DesktopLinkReading.Stale
            else -> DesktopLinkReading.Valid(link)
        }
    }

    /** The link's fields, or `null` when one is missing or the protocol would refuse it. */
    private fun linkOf(fields: Map<String, String>): DesktopLink? {
        val deviceId = fields[DEVICE]?.takeIf(::isDeviceId)
        val key = fields[KEY]?.takeIf(KeyPattern::matches)
        val name = fields[NAME]?.let(DeviceNames::valid)
        return if (deviceId != null && key != null && name != null && fields[PLATFORM] == DESKTOP) {
            DesktopLink(deviceId = deviceId, publicKey = key, name = name)
        } else {
            null
        }
    }

    private fun isDeviceId(id: String): Boolean {
        return id.length in 1..MAX_ID_LENGTH && id.none { char -> char in FORBIDDEN_IN_ID || char.isISOControl() }
    }

    /** The query's fields decoded, or `null` when one is badly encoded or a name comes twice. */
    private fun parameters(query: String): Map<String, String>? {
        val fields = mutableMapOf<String, String>()
        for (part in query.split(SEPARATOR)) {
            if (part.isEmpty()) {
                continue
            }
            val name = part.substringBefore(EQUALS)
            val value = percentDecode(part.substringAfter(EQUALS, missingDelimiterValue = "")) ?: return null
            if (fields.put(name, value) != null) {
                return null
            }
        }
        return fields
    }

    /** `%XX` as UTF-8 bytes; a lone `%` or a non-hex pair is bad. A `+` stays a plus: a base64 key holds them. */
    private fun percentDecode(value: String): String? {
        if ('%' !in value) {
            return value
        }
        val bytes = ArrayList<Byte>(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '%') {
                val byte = value.getOrNull(index + 1)?.digitToIntOrNull(HEX)?.let { high ->
                    value.getOrNull(index + 2)?.digitToIntOrNull(HEX)?.let { low -> high * HEX + low }
                } ?: return null
                bytes.add(byte.toByte())
                index += ESCAPE_LENGTH
            } else {
                char.toString().encodeToByteArray().forEach(bytes::add)
                index++
            }
        }
        return bytes.toByteArray().decodeToString()
    }
}

private const val PREFIX = "otto://add?"
private const val SEPARATOR = '&'
private const val EQUALS = '='
private const val DEVICE = "device"
private const val KEY = "key"
private const val NAME = "name"
private const val PLATFORM = "platform"
private const val EXPIRES = "exp"
private const val DESKTOP = "desktop"
private const val MAX_ID_LENGTH = 64
private const val HEX = 16
private const val ESCAPE_LENGTH = 3
private const val NOT_A_NUMBER = Long.MIN_VALUE
private const val FORBIDDEN_IN_ID = "/.#\$[]"

// A P-256 key in SPKI form is 91 bytes, 124 characters of base64; the range leaves the encodings' slack.
private val KeyPattern = Regex("[A-Za-z0-9+/_-]{80,200}={0,2}")
