package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import androidx.compose.runtime.Composable
import io.thernal.otto.features.otto.impl.domain.model.OttoPhoto

/**
 * Opens the system's photo picker, which needs no storage permission, and hands the photo chosen to [onPicked] —
 * scaled down and as a JPEG, ready for the message. `null` where the platform has no picker yet: the composer then
 * shows no attach key.
 */
@Composable
internal expect fun rememberOttoPhotoPicker(onPicked: (OttoPhoto) -> Unit): (() -> Unit)?
