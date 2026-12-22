package io.thernal.otto.features.home.impl.presentation.view.numbers

import androidx.compose.runtime.Composable
import io.thernal.otto.core.presentation.api.compose.state.collectAsState
import io.thernal.otto.core.presentation.api.viewmodel.creation.createViewModel

/** The Numbers place. [onSettings] shows the settings over it. */
@Composable
internal fun NumbersView(onSettings: () -> Unit) {
    val viewModel = createViewModel<NumbersViewModel>()
    NumbersContent(state = viewModel.store.collectAsState(), onSettings = onSettings)
}
