package io.thernal.otto.core.navigation.api.presentation.host

import io.thernal.otto.core.navigation.api.presentation.model.Route

/**
 * What Navigation3 keys an entry's content by. Its default is `toString()`, which two `data object Main`
 * routes of different features share — the transition between them would not run. The full name tells
 * them apart, and a `data class` route's `toString()` adds its arguments.
 */
@PublishedApi
internal fun routeContentKey(route: Route): String {
    val name = route::class.qualifiedName ?: route::class.toString()
    return "$name:$route"
}
