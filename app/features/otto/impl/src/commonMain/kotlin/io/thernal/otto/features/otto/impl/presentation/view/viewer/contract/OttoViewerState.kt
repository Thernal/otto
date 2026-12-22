package io.thernal.otto.features.otto.impl.presentation.view.viewer.contract

/** The saved file read as text: [path] and [text] once [isLoaded], [path] `null` when this phone has no copy. */
data class OttoViewerState(
    val isLoaded: Boolean = false,
    val path: String? = null,
    val text: String = "",
    val isCut: Boolean = false,
)
