package io.thernal.otto.desktop.desk

/** [bytes] in words: "512 B", "120 KB", "3.4 MB". */
internal fun sizeOf(bytes: Long): String = when {
    bytes < KILO -> "$bytes B"
    bytes < KILO * KILO -> "${bytes / KILO} KB"
    else -> "%.1f MB".format(bytes.toDouble() / (KILO * KILO))
}

private const val KILO = 1024L
