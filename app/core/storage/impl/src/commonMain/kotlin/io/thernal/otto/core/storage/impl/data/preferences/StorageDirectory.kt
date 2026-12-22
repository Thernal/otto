package io.thernal.otto.core.storage.impl.data.preferences

/**
 * The private directory the stores keep their files in: on Android the app's files directory, on iOS
 * Application Support, on the desktop the system's place for an app's data — none is visible to the user,
 * all survive updates. Built by `androidStorageDirectory(context)`, `iosStorageDirectory()` or
 * `jvmStorageDirectory(app)`, or from any path an app prefers.
 */
class StorageDirectory(
    val path: String,
) {
    fun file(name: String): String {
        return "${path.trimEnd('/')}/$name"
    }
}
