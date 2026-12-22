package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import androidx.compose.runtime.Composable

/** iOS has no Firebase yet, so no file reaches it to hand on: the system opener and share sheet wait for it. */
@Composable
internal actual fun rememberOttoFileOpener(): OttoFileOpener {
    return NoOttoFileOpener
}

private object NoOttoFileOpener : OttoFileOpener {
    override fun open(
        path: String,
        name: String,
        mime: String,
    ): Boolean {
        return false
    }

    override fun share(
        path: String,
        name: String,
        mime: String,
    ): Boolean {
        return false
    }
}
