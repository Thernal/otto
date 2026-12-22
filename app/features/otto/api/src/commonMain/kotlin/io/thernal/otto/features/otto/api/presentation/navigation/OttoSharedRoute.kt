package io.thernal.otto.features.otto.api.presentation.navigation

import androidx.compose.runtime.Immutable
import io.thernal.otto.core.navigation.api.presentation.model.Route

/** The chat with Otto as a screen of its own; [isSearch] opens the search, [messageId] is the message a link names. */
@Immutable
data class OttoSharedRoute(
    val isSearch: Boolean = false,
    val messageId: String? = null,
) : Route
