package io.thernal.otto.features.people.impl.presentation.navigation

import io.thernal.otto.core.navigation.api.domain.DeepLinkRequest
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkHandler
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkOutcome
import io.thernal.otto.features.home.api.presentation.navigation.HomeSharedRoute
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute

/**
 * `otto://request/<requestId>` and `otto://person/<personId>`, which a person's pushes carry, and `otto://join?…`,
 * another person's invitation; each above the home.
 */
class PeopleDeepLinkHandler : DeepLinkHandler {
    override val pages: Set<String> = setOf(REQUEST_PAGE, PERSON_PAGE, JOIN_PAGE)

    override suspend fun resolve(request: DeepLinkRequest): DeepLinkOutcome {
        if (request.deepLink.page == JOIN_PAGE) {
            val join = PeopleSharedRoute.Join(link = request.deepLink.raw)
            return DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute, join))
        }
        val id = request.deepLink.pathSegments.getOrNull(1)?.takeIf(String::isNotEmpty)
            ?: return DeepLinkOutcome.Rejected(reason = "the link names nobody")
        val route = if (request.deepLink.page == REQUEST_PAGE) {
            PeopleSharedRoute.Request(requestId = id)
        } else {
            PeopleSharedRoute.OfPerson(personId = id)
        }
        return DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute, route))
    }
}

private const val REQUEST_PAGE = "request"
private const val PERSON_PAGE = "person"
private const val JOIN_PAGE = "join"
