package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import androidx.compose.runtime.Immutable

/**
 * [onPairAgain]: pairing again at a computer, which trusts its cards. [onChat] and [onSearch]: Otto's messages as a page
 * of their own, from the tab that shows its window.
 */
@Immutable
data class OttoCallbacks(
    val onBack: () -> Unit,
    val onPairAgain: () -> Unit,
    val onChat: () -> Unit = {},
    val onSearch: () -> Unit = {},
)
