package io.thernal.otto.features.otto.impl.presentation.view.otto.model

import androidx.compose.runtime.Immutable

/** A link at a title's end; [route] is where it lands. */
@Immutable
data class OttoSayLinkItem(
    val label: String,
    val route: String,
)
