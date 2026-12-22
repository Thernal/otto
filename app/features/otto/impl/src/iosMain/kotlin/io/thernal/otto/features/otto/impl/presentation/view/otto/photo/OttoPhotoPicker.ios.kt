package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import androidx.compose.runtime.Composable
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto

/** Android first: the iOS picker is not written yet. */
@Composable
internal actual fun rememberOttoPhotoPicker(onPicked: (OttoPhoto) -> Unit): (() -> Unit)? = null
