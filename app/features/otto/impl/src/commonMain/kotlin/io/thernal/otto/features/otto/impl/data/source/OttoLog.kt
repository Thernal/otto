package io.thernal.otto.features.otto.impl.data.source

/** A line for the device's log: what went wrong and was left as it is. */
fun interface OttoLog {
    fun warn(message: String)
}

expect fun ottoLog(): OttoLog
