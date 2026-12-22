package io.thernal.otto.core.designsystem.components.path

/**
 * The whole [path] when it [fits], else an ellipsis and the longest end of it that does. [fits] must hold for every
 * shorter end of a text it holds for.
 */
internal fun cutAtStart(
    path: String,
    fits: (String) -> Boolean,
): String {
    if (fits(path)) {
        return path
    }
    var dropped = 1
    var most = path.length
    while (dropped < most) {
        val middle = (dropped + most) / 2
        if (fits(ELLIPSIS + path.substring(middle))) {
            most = middle
        } else {
            dropped = middle + 1
        }
    }
    return ELLIPSIS + path.substring(dropped)
}

private const val ELLIPSIS = "…"
