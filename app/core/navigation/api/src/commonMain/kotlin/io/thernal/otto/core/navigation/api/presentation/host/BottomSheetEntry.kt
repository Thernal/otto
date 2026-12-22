package io.thernal.otto.core.navigation.api.presentation.host

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.EntryProviderScope
import io.thernal.otto.core.navigation.api.presentation.model.Route

/** [androidx.navigation3.runtime.NavEntry] metadata key the installed [NavigationHost] checks. */
const val BOTTOM_SHEET_METADATA_KEY = "nav-bottom-sheet"

/** Registers [K] to render inside a bottom sheet instead of the primary pane. */
inline fun <reified K : Route> EntryProviderScope<in K>.bottomSheetEntry(noinline content: @Composable (K) -> Unit) {
    entry<K>(
        clazzContentKey = { route -> routeContentKey(route) },
        metadata = mapOf(BOTTOM_SHEET_METADATA_KEY to true),
        content = content,
    )
}
