package io.thernal.otto.features.auth.impl.presentation.view.notify

import androidx.compose.runtime.Composable
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel

@Composable
internal fun NotifyView() {
    val viewModel = createViewModel<NotifyViewModel>()
    val store = viewModel.store

    NotifyContent(onIntent = { intent -> store.postIntent(intent) })
}
