package io.thernal.otto.features.otto.api.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

/** The files agents handed the owner; [fileId] is opened at once. */
@Immutable
data class OttoFilesSharedRoute(
    val fileId: String? = null,
) : Route
