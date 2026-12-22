package io.thernal.otto.core.platform.api.domain

/**
 * Set-up done at once when the process starts, before the app handles anything the system hands it — a push, a
 * notification's button. A feature's `wiring` adds one into the graph's set; [start] blocks the start, so it only
 * installs what such a component needs and leaves the work to an [AppWork].
 */
fun interface AppStart {
    fun start()
}
