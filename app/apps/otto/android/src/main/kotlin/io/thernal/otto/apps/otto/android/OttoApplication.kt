package io.thernal.otto.apps.otto.android

import android.app.Application
import io.thernal.otto.apps.otto.shared.OttoGraph
import io.thernal.otto.apps.otto.shared.createOttoGraph
import io.thernal.otto.apps.otto.shared.startAppWork
import io.thernal.otto.core.platform.api.data.PlatformContext

class OttoApplication : Application() {
    val graph: OttoGraph by lazy { createOttoGraph(PlatformContext(this)) }

    // Here, not with the first screen: a push that wakes the process stores its message before anyone looks.
    override fun onCreate() {
        super.onCreate()
        startAppWork(graph)
    }
}
