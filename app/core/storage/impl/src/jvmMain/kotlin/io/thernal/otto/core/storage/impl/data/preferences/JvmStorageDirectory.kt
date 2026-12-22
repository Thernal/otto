package io.thernal.otto.core.storage.impl.data.preferences

import java.io.File

/**
 * The desktop's [StorageDirectory] for [app]: the place each system keeps an application's own data, private to the
 * user and kept across updates — `~/Library/Application Support/<app>/storage` on macOS, `%APPDATA%\<app>\storage` on
 * Windows, `$XDG_DATA_HOME/<app>/storage` (or `~/.local/share/<app>/storage`) elsewhere. A JVM has no bundle to name
 * the app, so the application's graph passes [app].
 */
fun jvmStorageDirectory(
    app: String,
    system: String = System.getProperty("os.name").orEmpty(),
    home: String = System.getProperty("user.home").orEmpty(),
    environment: (String) -> String? = System::getenv,
): StorageDirectory {
    require(app.isNotBlank()) { "The app's name names its storage directory." }
    val base = when {
        system.startsWith("Mac", ignoreCase = true) -> "$home/Library/Application Support"
        system.startsWith("Windows", ignoreCase = true) -> environment("APPDATA") ?: "$home/AppData/Roaming"
        else -> environment("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share"
    }
    return StorageDirectory(File(File(base, app), "storage").path)
}
