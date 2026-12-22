package io.thernal.otto.features.sessions.impl.presentation.view.load.contract

import androidx.compose.runtime.Immutable

@Immutable
data class LoadCallbacks(
    val onBack: () -> Unit,
    val onChoose: (String) -> Unit = {},
    val onAgree: (topic: String, on: String) -> Unit = { _, _ -> },
)
