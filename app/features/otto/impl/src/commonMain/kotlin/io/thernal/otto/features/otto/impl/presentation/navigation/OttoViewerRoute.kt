package io.thernal.otto.features.otto.impl.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind

/** A saved file read in the app — markdown rendered, text as it is — by its id; [name] heads the screen. */
@Immutable
data class OttoViewerRoute(
    val fileId: String,
    val name: String,
    val mime: String,
    val kind: OttoFileKind,
) : Route
