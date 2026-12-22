package io.thernal.otto.core.daemon

import java.io.File

/**
 * The files the daemon of this computer keeps and names: under the owner's home on a Mac and a Linux, and inside
 * WSL2, reached through `\\wsl$`, on Windows. Every path the daemon sends (`~/…` or absolute) is read through
 * [file]. On Windows the first call may start `wsl.exe`, so it belongs off the UI thread.
 */
class DaemonFiles(
    private val os: HostOs = HostOs.current,
    private val userHome: String = System.getProperty("user.home"),
    private val wsl: () -> WslLocation? = { null },
) {
    /** The file the daemon's [path] names, as this app opens it. */
    fun file(path: String): File {
        val isInWsl = os == HostOs.Windows && isLinuxPath(path)
        val location = wsl.takeIf { isInWsl }?.invoke()
        return File(location?.windowsPath(path) ?: expandHome(path = path, home = userHome))
    }

    private fun isLinuxPath(path: String): Boolean = path == "~" || path.startsWith("~/") || path.startsWith("/")

    companion object {
        private val search by lazy { WslSearch() }

        /** This computer's. */
        val current: DaemonFiles = DaemonFiles(wsl = { search.find() })
    }
}

/** [path] with a leading `~` made this [home]; any other path stays. */
fun expandHome(
    path: String,
    home: String = System.getProperty("user.home"),
): String = when {
    path == "~" -> home
    path.startsWith("~/") -> home + path.removePrefix("~")
    else -> path
}
