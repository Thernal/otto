package io.thernal.otto.features.otto.impl.presentation.view.otto.action.model

import androidx.compose.runtime.Immutable

@Immutable
data class OttoActionScriptItem(
    val sha256: String,
    val text: String,
)
