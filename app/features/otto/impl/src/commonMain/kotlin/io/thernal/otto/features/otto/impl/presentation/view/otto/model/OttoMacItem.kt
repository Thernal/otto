package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable

/** Otto's Mac as the top bar says it: its [name], whether it reports, and [age], how long since it was seen. */
@Immutable
data class OttoMacItem(
    val name: String,
    val isOnline: Boolean,
    val age: String,
)
