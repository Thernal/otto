package io.thernal.otto.desktop.desk

/** A computer's path as it is shown and compared: its home folder as `~`. */
internal fun homeRelative(path: String): String = path.replace(HOME_DIRECTORY, "~")

private val HOME_DIRECTORY = Regex("^/(Users|home)/[^/]+")
