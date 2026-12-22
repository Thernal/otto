package io.thernal.otto.core.console

import io.thernal.otto.core.presentation.api.store.observer.StoreEvent
import io.thernal.otto.core.presentation.api.store.observer.StoreObserver
import io.thernal.console.core.log.Log
import io.thernal.console.core.log.LogLevel
import io.thernal.console.runtime.console.Console

/** Every intent, state change, effect and action of every store, grouped by the trace that caused it. */
internal class ConsoleStoreObserver : StoreObserver {
    override fun onEvent(event: StoreEvent) {
        Console.notify {
            Log(
                message = "${event.store} $event",
                tag = TAG,
                level = event.level(),
                groupId = event.trace.id.toString(),
            )
        }
    }

    private fun StoreEvent.level(): LogLevel {
        return when (this) {
            is StoreEvent.Intent -> LogLevel.Info
            is StoreEvent.State -> LogLevel.Debug
            is StoreEvent.Effect -> LogLevel.Success
            is StoreEvent.Action -> LogLevel.Verbose
        }
    }
}

private const val TAG = "Store"
