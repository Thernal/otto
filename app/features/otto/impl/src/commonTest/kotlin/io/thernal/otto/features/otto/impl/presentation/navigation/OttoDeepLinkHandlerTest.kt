package io.thernal.otto.features.otto.impl.presentation.navigation

import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.otto.api.presentation.navigation.OttoFilesSharedRoute
import io.thernal.otto.features.otto.api.domain.model.OttoHandedFile
import io.thernal.otto.features.otto.impl.domain.repository.OttoFileRepository
import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.mock
import io.thernal.otto.core.navigation.api.domain.DeepLink
import io.thernal.otto.core.navigation.api.domain.DeepLinkBase
import io.thernal.otto.core.navigation.api.domain.DeepLinkRequest
import io.thernal.otto.core.navigation.api.domain.DeepLinkSource
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkOutcome
import io.thernal.otto.features.home.api.presentation.navigation.HomeSharedRoute
import io.thernal.otto.features.otto.api.presentation.navigation.OttoDeepLinks
import io.thernal.otto.features.otto.api.presentation.navigation.OttoSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionAnchor
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.test.runTest

class OttoDeepLinkHandlerTest {
    private val ottoFileRepository = mock<OttoFileRepository>()
    private val handler = OttoDeepLinkHandler(ottoFileRepository = ottoFileRepository)

    @Test
    fun `a task's link is built on the app scheme with the task in its query`() {
        assertEquals("otto://task?id=-OfT1a2b", OttoDeepLinks.task(taskId = "-OfT1a2b"))
        assertEquals(setOf("task", "chat", "agent", "otto"), handler.pages)
    }

    @Test
    fun `a chat's link is built with the profile in its query`() {
        assertEquals("otto://chat?profile=work", OttoDeepLinks.chat(profile = "work"))
    }

    @Test
    fun `a task's link opens the home`() = runTest {
        val outcome = handler.resolve(request(page = "task", query = mapOf("id" to listOf("-OfT1a2b"))))

        assertEquals(DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute)), outcome)
    }

    @Test
    fun `a chat's link opens the home`() = runTest {
        val outcome = handler.resolve(request(page = "chat", query = mapOf("profile" to listOf("work"))))

        assertEquals(DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute)), outcome)
    }

    @Test
    fun `an agent's link opens its chat above the home`() = runTest {
        val outcome = handler.resolve(agent(at = null))

        assertEquals(chat(anchor = null), outcome)
    }

    @Test
    fun `an agent's link lands at the question it names`() = runTest {
        assertEquals(chat(SessionAnchor.Ask(askId = "-OfR0a")), handler.resolve(agent(at = "ask:-OfR0a")))
    }

    @Test
    fun `an agent's link lands at its permission`() = runTest {
        assertEquals(chat(SessionAnchor.Permission), handler.resolve(agent(at = "permission")))
    }

    @Test
    fun `an agent's link lands at its screen`() = runTest {
        assertEquals(chat(SessionAnchor.Screen), handler.resolve(agent(at = "screen")))
    }

    @Test
    fun `an agent's link lands at its failure`() = runTest {
        assertEquals(chat(SessionAnchor.Failure), handler.resolve(agent(at = "failure")))
    }

    @Test
    fun `an agent's link lands at its result`() = runTest {
        assertEquals(chat(SessionAnchor.Result), handler.resolve(agent(at = "result")))
    }

    @Test
    fun `an unknown or empty point lands at the chat's end`() = runTest {
        assertEquals(chat(anchor = null), handler.resolve(agent(at = "diff")))
        assertEquals(chat(anchor = null), handler.resolve(agent(at = "ask:")))
    }

    @Test
    fun `an agent's link without its session is rejected`() = runTest {
        val outcome = handler.resolve(request(page = "agent", ids = listOf("m1")))

        assertIs<DeepLinkOutcome.Rejected>(outcome)
    }

    @Test
    fun `Otto's link opens its terminal`() = runTest {
        everySuspend { ottoFileRepository.handedIn(messageId = "1793-0001") } returns null

        assertEquals(above(OttoSharedRoute), handler.resolve(request(page = "otto")))
        assertEquals(
            above(OttoSharedRoute),
            handler.resolve(request(page = "otto", query = mapOf("at" to listOf("1793-0001")))),
        )
    }

    @Test
    fun `Otto's link to a message that hands over a file opens the file`() = runTest {
        everySuspend { ottoFileRepository.handedIn(messageId = "1793-0002") } returns OttoHandedFile(
            messageId = "1793-0002",
            fileId = "f1",
            name = "plan.md",
            mime = "text/markdown",
            size = 1,
            title = null,
            path = null,
            createdAt = 1,
        )

        val outcome = handler.resolve(request(page = "otto", query = mapOf("at" to listOf("1793-0002"))))

        assertEquals(above(OttoFilesSharedRoute(fileId = "f1")), outcome)
    }

    private fun agent(at: String?): DeepLinkRequest {
        val query = at?.let { point -> mapOf("at" to listOf(point)) }.orEmpty()
        return request(page = "agent", ids = listOf("m1", "s1"), query = query)
    }

    private fun chat(anchor: SessionAnchor?): DeepLinkOutcome {
        val route = SessionSharedRoute(macId = "m1", sessionId = "s1", anchor = anchor)
        return DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute, route))
    }

    private fun above(route: Route): DeepLinkOutcome {
        return DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute, route))
    }

    private fun request(
        page: String,
        query: Map<String, List<String>> = emptyMap(),
        ids: List<String> = emptyList(),
    ): DeepLinkRequest {
        return DeepLinkRequest(
            deepLink = DeepLink(
                raw = "otto://$page",
                base = DeepLinkBase(OttoDeepLinks.SCHEME),
                scheme = "otto",
                host = page,
                pathSegments = listOf(page) + ids,
                query = query,
            ),
            source = DeepLinkSource.PUSH_NOTIFICATION,
        )
    }
}
