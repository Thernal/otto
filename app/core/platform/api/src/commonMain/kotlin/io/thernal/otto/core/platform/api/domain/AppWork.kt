package io.thernal.otto.core.platform.api.domain

/**
 * Work that lasts as long as the app's process: what keeps the phone and the database in step without a
 * screen open. A feature's `wiring` adds one into the graph's set; the app starts each once, when the process
 * starts — a push that wakes the app starts it too. [run] returns only when it has nothing left to do, and
 * handles its own failures: one that escapes is reported and ends only that work.
 */
fun interface AppWork {
    suspend fun run()
}
