package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable

@Immutable
data class OttoStatus(
    val phase: OttoPhase,
    val context: Int?,
    val lastLine: String?,
    val isTyping: Boolean = false,
)
