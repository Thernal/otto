package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import androidx.compose.runtime.Composable

/** Hands a file saved on this phone to the system: shown by the app that opens its type, or shared. */
internal interface OttoFileOpener {
    /** `false` when no app opens [mime]. */
    fun open(
        path: String,
        name: String,
        mime: String,
    ): Boolean

    /** `false` when the file cannot be shared. */
    fun share(
        path: String,
        name: String,
        mime: String,
    ): Boolean
}

@Composable
internal expect fun rememberOttoFileOpener(): OttoFileOpener
