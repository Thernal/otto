package io.thernal.otto.apps.otto.shared

import io.thernal.otto.core.domain.safecall.FailureReporting
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Runs every feature's `AppStart` of [graph], then starts its `AppWork`, each in its own coroutine for the rest of
 * the process. Call it once, right after creating the graph. A failure that escapes a work is reported and ends
 * that one alone.
 */
fun startAppWork(
    graph: OttoGraph,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    val reporter = CoroutineExceptionHandler { _, error ->
        FailureReporting.reporter.report(error = error, isUnexpected = true)
    }
    graph.appStarts.forEach { start -> start.start() }
    val scope = CoroutineScope(SupervisorJob() + dispatcher + reporter)
    graph.appWork.forEach { work -> scope.launch { work.run() } }
}
