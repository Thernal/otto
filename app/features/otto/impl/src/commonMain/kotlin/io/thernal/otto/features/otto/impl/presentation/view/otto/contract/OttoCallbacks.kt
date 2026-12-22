package io.thernal.otto.features.otto.impl.presentation.view.otto.contract

import androidx.compose.runtime.Immutable

/** [onPairAgain]: pairing again at a computer, which trusts its cards. */
@Immutable
data class OttoCallbacks(
    val onBack: () -> Unit,
    val onPairAgain: () -> Unit,
)
