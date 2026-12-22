package io.thernal.otto.features.otto.impl.presentation.view.otto.action.model

import androidx.compose.runtime.Immutable

/** One argument as the owner reads it: a value as it stands, or the label of the input that fills it. */
@Immutable
data class OttoActionArgItem(
    val text: String,
    val isInput: Boolean,
)
