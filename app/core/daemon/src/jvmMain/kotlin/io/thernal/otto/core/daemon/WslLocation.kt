package io.thernal.otto.core.daemon

/**
 * A home folder inside a WSL2 distribution as Windows reaches it: [root] is the distribution's share
 * (`\\wsl$\Ubuntu`) and [home] the folder's own Linux path (`/home/ada`).
 */
data class WslLocation(
    val root: String,
    val home: String,
) {
    /** The Windows path of the Linux [path]: an absolute one, or one from `~`. */
    fun windowsPath(path: String): String {
        val absolute = when {
            path == "~" -> home
            path.startsWith("~/") -> home.removeSuffix("/") + path.removePrefix("~")
            else -> path
        }
        return root + absolute.replace('/', '\\')
    }

    companion object {
        /** The server and the distribution. */
        private const val SHARE_PARTS = 2

        /** The folder a `\\wsl$\<distro>\…` (or `\\wsl.localhost\…`) path names, or `null` for any other path. */
        fun parse(windowsPath: String): WslLocation? {
            val parts = windowsPath.trim().removePrefix("\\\\").split('\\').filter(String::isNotEmpty)
            if (!windowsPath.trim().startsWith("\\\\") || parts.size < SHARE_PARTS) {
                return null
            }
            val root = "\\\\" + parts.take(SHARE_PARTS).joinToString("\\")
            return WslLocation(root = root, home = "/" + parts.drop(SHARE_PARTS).joinToString("/"))
        }
    }
}
