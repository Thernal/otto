package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import androidx.compose.runtime.Composable
import io.thernal.otto.features.otto.impl.domain.model.OttoPickedFile

/**
 * Opens the system's document picker for a file of any type and hands what it chose to [onPicked]: where the file is,
 * its name, type and size — the bytes are not read here. `null` where the platform has no picker yet: the composer
 * then shows no file key.
 */
@Composable
internal expect fun rememberOttoFilePicker(onPicked: (OttoPickedFile) -> Unit): (() -> Unit)?
