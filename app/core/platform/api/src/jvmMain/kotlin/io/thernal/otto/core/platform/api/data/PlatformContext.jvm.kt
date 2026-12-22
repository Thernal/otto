package io.thernal.otto.core.platform.api.data

import java.nio.file.Path

/**
 * The desktop's launcher names the directory the app keeps its own files in (its databases, histories and saved
 * files): a JVM has no sandbox to ask for one. The launcher creates it.
 */
actual class PlatformContext(val filesDirectory: Path)
