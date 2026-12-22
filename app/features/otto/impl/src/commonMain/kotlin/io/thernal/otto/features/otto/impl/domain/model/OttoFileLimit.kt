package io.thernal.otto.features.otto.impl.domain.model

import io.thernal.otto.core.protocol.FILE_UPLOAD_MAX_BYTES

/** The largest file the phone sends: 20 MB (20 971 520 bytes), all of it through the database. */
const val OTTO_FILE_MAX_BYTES: Long = FILE_UPLOAD_MAX_BYTES

/** What the size a file reports allows. */
enum class OttoFileVerdict {
    Accepted,
    TooLarge,

    /** The system gave no size, or an empty or negative one: the file cannot be checked, so it is not sent. */
    Unreadable,
}

/** The decision on a file by its reported [size] in bytes — pure, so it needs no real file. */
fun ottoFileVerdict(size: Long?): OttoFileVerdict {
    return when {
        size == null || size <= 0 -> OttoFileVerdict.Unreadable
        size > OTTO_FILE_MAX_BYTES -> OttoFileVerdict.TooLarge
        else -> OttoFileVerdict.Accepted
    }
}
