package io.thernal.otto.core.console

import io.thernal.otto.core.navigation.api.presentation.log.NavigationEvent
import io.thernal.otto.core.navigation.api.presentation.log.NavigationEventSink
import io.thernal.console.core.log.Log
import io.thernal.console.core.log.LogLevel
import io.thernal.console.runtime.console.Console

internal class ConsoleNavigationEventSink : NavigationEventSink {
    override fun emit(event: NavigationEvent) {
        Console.notify {
            Log(
                message = "${event.message}\n${event.detail}",
                tag = TAG,
                level = if (event is NavigationEvent.Blocked) {
                    LogLevel.Warning
                } else {
                    LogLevel.Info
                },
            )
        }
    }
}

private const val TAG = "Navigation"
