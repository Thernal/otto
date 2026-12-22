package io.thernal.otto.features.otto.impl.data.source

import io.thernal.otto.core.platform.api.data.PlatformContext
import okio.ByteString
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

/** Where the files handed to the owner are kept on this phone, a folder of its own for each file. */
interface OttoFileStorage {
    /** Writes [bytes] as [name] — made safe — and gives the path of the copy. */
    fun save(
        fileId: String,
        name: String,
        bytes: ByteString,
    ): String

    fun exists(path: String): Boolean

    /** The first [limit] bytes of the copy at [path] and whether more follow; `null` when there is none. */
    fun head(
        path: String,
        limit: Int,
    ): OttoFileHead?
}

class OttoFileHead(
    val bytes: ByteString,
    val isCut: Boolean,
)

/** [fileSystem] is the platform's own, `FileSystem.SYSTEM`, which common code cannot name. */
class OttoFileStorageImpl(
    private val root: Path,
    private val fileSystem: FileSystem,
) : OttoFileStorage {
    override fun save(
        fileId: String,
        name: String,
        bytes: ByteString,
    ): String {
        val folder = root / safeOttoFileName(name = fileId)
        fileSystem.createDirectories(folder)
        val path = folder / safeOttoFileName(name = name)
        fileSystem.write(path) { write(bytes) }
        return path.toString()
    }

    override fun exists(path: String): Boolean {
        return fileSystem.exists(path.toPath())
    }

    override fun head(
        path: String,
        limit: Int,
    ): OttoFileHead? {
        val file = path.toPath()
        if (!fileSystem.exists(file)) {
            return null
        }
        return fileSystem.read(file) {
            val bytes = readByteString(minOf(limit.toLong(), fileSystem.metadata(file).size ?: limit.toLong()))
            OttoFileHead(bytes = bytes, isCut = !exhausted())
        }
    }
}

/** A name that stays in its folder: the last segment, no control characters, no leading dot, never empty. */
internal fun safeOttoFileName(name: String): String {
    val last = name.substringAfterLast('/').substringAfterLast('\\')
    val clean = last.filterNot { char -> char.isISOControl() }.trim().trimStart('.').trim()
    return clean.take(NAME_MAX).ifEmpty { FALLBACK_NAME }
}

private const val NAME_MAX = 120
private const val FALLBACK_NAME = "file"

expect fun ottoFileStorage(platformContext: PlatformContext): OttoFileStorage
