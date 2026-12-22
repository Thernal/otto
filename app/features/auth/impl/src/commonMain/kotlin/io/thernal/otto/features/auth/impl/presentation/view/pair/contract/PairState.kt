package io.thernal.otto.features.auth.impl.presentation.view.pair.contract

import io.thernal.otto.core.presentation.api.string.UiString

/**
 * [refusedCode]: the last code that did not pair, so the camera, still seeing it, does not try it again. [name] is
 * what this phone will be called, [suggestedName] the default one made for it — a [name] that differs is the owner's.
 */
data class PairState(
    val code: String = "",
    val name: String = "",
    val suggestedName: String = "",
    val nameError: UiString? = null,
    val codeError: UiString? = null,
    val isPairing: Boolean = false,
    val refusedCode: String? = null,
)
