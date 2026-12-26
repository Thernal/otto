package io.thernal.otto.features.people.impl.presentation.navigation

import io.thernal.otto.core.navigation.api.domain.DeepLink
import io.thernal.otto.core.navigation.api.domain.DeepLinkBase
import io.thernal.otto.core.navigation.api.domain.DeepLinkRequest
import io.thernal.otto.core.navigation.api.domain.DeepLinkSource
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkOutcome
import io.thernal.otto.features.home.api.presentation.navigation.HomeSharedRoute
import io.thernal.otto.features.people.api.presentation.navigation.PeopleSharedRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class PeopleDeepLinkHandlerTest {
    private val handler = PeopleDeepLinkHandler()

    private suspend fun open(vararg segments: String): DeepLinkOutcome {
        val link = DeepLink(
            raw = "otto://" + segments.joinToString("/"),
            base = DeepLinkBase(uri = "otto://"),
            scheme = "otto",
            host = segments.first(),
            pathSegments = segments.toList(),
            query = emptyMap(),
        )
        return handler.resolve(request = DeepLinkRequest(deepLink = link, source = DeepLinkSource.EXTERNAL_LINK))
    }

    @Test
    fun `a request's push opens it, a person's push opens them`() = runTest {
        assertEquals(
            DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute, PeopleSharedRoute.Request(requestId = "r1"))),
            open("request", "r1"),
        )
        assertEquals(
            DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute, PeopleSharedRoute.OfPerson(personId = "p1"))),
            open("person", "p1"),
        )
    }

    @Test
    fun `an invitation opens the page that takes it, whole`() = runTest {
        assertEquals(
            DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute, PeopleSharedRoute.Join(link = "otto://join"))),
            open("join"),
        )
    }

    @Test
    fun `a link that names nobody is rejected`() = runTest {
        assertIs<DeepLinkOutcome.Rejected>(open("person"))
    }
}
