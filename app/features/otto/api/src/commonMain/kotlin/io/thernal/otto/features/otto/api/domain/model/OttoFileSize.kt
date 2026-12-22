package io.thernal.otto.features.otto.api.domain.model

/** [bytes] as people read it: `812 B`, `1.5 KB`, `2.0 GB` (1024-based, one decimal). */
fun ottoFileSizeText(bytes: Long): String {
    if (bytes < KILO) {
        return "$bytes B"
    }
    var unit = 0
    var scaled = bytes.toDouble()
    while (scaled >= KILO && unit < UNITS.lastIndex) {
        scaled /= KILO
        unit++
    }
    val tenths = (scaled * TEN).toLong()
    return "${tenths / TEN}.${tenths % TEN} ${UNITS[unit]}"
}

private const val KILO = 1024.0
private const val TEN = 10
private val UNITS = listOf("B", "KB", "MB", "GB", "TB")
