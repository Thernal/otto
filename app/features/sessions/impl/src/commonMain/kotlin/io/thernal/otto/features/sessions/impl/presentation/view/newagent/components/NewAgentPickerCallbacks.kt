package io.thernal.otto.features.sessions.impl.presentation.view.newagent.components

import androidx.compose.runtime.Immutable

@Immutable
internal data class NewAgentPickerCallbacks(
    val onChoose: (Int) -> Unit,
    val onBranch: (String) -> Unit,
    val onBrowse: () -> Unit,
    val onDismiss: () -> Unit,
)
