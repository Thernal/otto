package io.thernal.otto.core.daemon

/** The system the app runs on: what its keys, menus, paths and words follow. */
enum class HostOs {
    MacOs,
    Linux,
    Windows,
    ;

    companion object {
        /** This computer's. */
        val current: HostOs = of(System.getProperty("os.name").orEmpty())

        /** [osName] as Java's `os.name` writes it; anything that is neither a Mac nor Windows is a Linux. */
        fun of(osName: String): HostOs = when {
            osName.startsWith("Mac", ignoreCase = true) -> MacOs
            osName.startsWith("Windows", ignoreCase = true) -> Windows
            else -> Linux
        }
    }
}
