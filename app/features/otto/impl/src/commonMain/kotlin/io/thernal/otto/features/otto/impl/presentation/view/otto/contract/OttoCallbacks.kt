package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import androidx.compose.runtime.Immutable
import io.thernal.otto.features.otto.impl.presentation.view.otto.contract.OttoCallbacks

/** What leaves Otto's page: back, and the files agents handed the owner. */
@Immutable
data class OttoCallbacks(
    val onBack: () -> Unit,
    val onFiles: () -> Unit,
)
