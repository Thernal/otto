package io.thernal.otto.core.presentation.api.viewmodel.coroutine

import androidx.lifecycle.ViewModel
import io.thernal.otto.core.domain.failure.Failure
import io.thernal.otto.core.domain.safecall.FailureReporting

/** Reports [error] to `FailureReporting`; a [Failure] is expected, anything else is not. */
fun ViewModel.reportUncaughtError(error: Throwable) {
    FailureReporting.reporter.report(error = error, isUnexpected = error !is Failure)
}
