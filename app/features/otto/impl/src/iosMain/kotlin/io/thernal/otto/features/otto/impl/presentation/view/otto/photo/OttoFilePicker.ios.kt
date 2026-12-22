package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import androidx.compose.runtime.Composable
import io.thernal.otto.features.otto.impl.domain.model.OttoPickedFile

/** Android first: the iOS picker is not written yet. */
@Composable
internal actual fun rememberOttoFilePicker(onPicked: (OttoPickedFile) -> Unit): (() -> Unit)? = null
