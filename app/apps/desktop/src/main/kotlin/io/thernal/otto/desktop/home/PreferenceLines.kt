package io.thernal.otto.desktop.home

import java.util.prefs.Preferences

/** The lines kept under [key] by [putLines]. */
internal fun Preferences.lines(key: String): List<String> {
    return generateSequence(0) { it + 1 }
        .map { part -> get(partKey(key = key, part = part), "") }
        .takeWhile { it.isNotEmpty() }
        .joinToString("")
        .split('\n')
        .filter { it.isNotBlank() }
}

/** Keeps [lines] under [key]: in parts, as a preference holds no more than [Preferences.MAX_VALUE_LENGTH]. */
internal fun Preferences.putLines(
    key: String,
    lines: Collection<String>,
) {
    val parts = lines.joinToString("\n").chunked(Preferences.MAX_VALUE_LENGTH)
    parts.forEachIndexed { part, text -> put(partKey(key = key, part = part), text) }
    // The end of the list: a part left from a longer one is not read.
    put(partKey(key = key, part = parts.size), "")
}

private fun partKey(
    key: String,
    part: Int,
): String {
    return if (part == 0) {
        key
    } else {
        "$key.$part"
    }
}
