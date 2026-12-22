package io.thernal.otto.features.settings.impl.presentation.view.settings.model

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.presentation.api.string.UiString

/** The name being typed for the device [deviceId]; [error] is shown under the field. */
@Immutable
data class RenameDraft(
    val deviceId: String,
    val text: String,
    val error: UiString? = null,
)
