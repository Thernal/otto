package io.thernal.otto.features.otto.impl.data.source

import okio.ByteString

/** The storage in memory: a copy by its path; [saves] counts what was written. */
class FakeOttoFileStorage : OttoFileStorage {
    val files = mutableMapOf<String, ByteString>()
    var saves = 0

    override fun save(
        fileId: String,
        name: String,
        bytes: ByteString,
    ): String {
        saves += 1
        val path = "/otto-files/$fileId/${safeOttoFileName(name = name)}"
        files[path] = bytes
        return path
    }

    override fun exists(path: String): Boolean {
        return path in files
    }

    override fun head(
        path: String,
        limit: Int,
    ): OttoFileHead? {
        val bytes = files[path] ?: return null
        return OttoFileHead(bytes = bytes.substring(0, minOf(limit, bytes.size)), isCut = bytes.size > limit)
    }
}
