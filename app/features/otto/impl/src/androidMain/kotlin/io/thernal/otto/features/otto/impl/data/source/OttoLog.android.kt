package io.thernal.otto.features.otto.impl.data.source

import android.util.Log

actual fun ottoLog(): OttoLog {
    return OttoLog { message -> Log.w(TAG, message) }
}

private const val TAG = "Otto"
