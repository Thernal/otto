package io.thernal.otto.features.auth.impl.presentation.view.notify.contract

sealed interface NotifyIntent {
    data object Answer : NotifyIntent
}
