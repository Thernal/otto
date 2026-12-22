package io.thernal.otto.core.platform.api.data

import android.content.Context

actual class PlatformContext(context: Context) {
    /** Always the application context, so the graph never holds an activity. */
    val context: Context = context.applicationContext
}
