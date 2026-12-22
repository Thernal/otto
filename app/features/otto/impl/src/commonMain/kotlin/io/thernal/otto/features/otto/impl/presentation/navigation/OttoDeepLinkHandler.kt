package io.thernal.otto.features.otto.impl.presentation.navigation

import io.thernal.otto.core.navigation.api.domain.DeepLinkRequest
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkHandler
import io.thernal.otto.core.navigation.api.presentation.deeplink.DeepLinkOutcome
import io.thernal.otto.core.navigation.api.presentation.model.Route
import io.thernal.otto.features.home.api.presentation.navigation.HomeSharedRoute
import io.thernal.otto.features.otto.api.presentation.navigation.OttoDeepLinks
import io.thernal.otto.features.otto.api.presentation.navigation.OttoSharedRoute
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionAnchor
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionSharedRoute

/**
 * An agent's link opens its chat and Otto's link the chat with Otto, each above the home so back returns to the
 * tabs; the task and chat links of older pushes open the home alone.
 */
class OttoDeepLinkHandler : DeepLinkHandler {
    override val pages: Set<String> = setOf(
        OttoDeepLinks.TASK_PAGE,
        OttoDeepLinks.CHAT_PAGE,
        OttoDeepLinks.AGENT_PAGE,
        OttoDeepLinks.OTTO_PAGE,
    )

    override suspend fun resolve(request: DeepLinkRequest): DeepLinkOutcome {
        return when (request.deepLink.page) {
            OttoDeepLinks.AGENT_PAGE -> resolveAgent(request)
            OttoDeepLinks.OTTO_PAGE -> above(OttoSharedRoute(messageId = request.deepLink.query(OttoDeepLinks.AT)))
            else -> DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute))
        }
    }

    /** `agent/<macId>/<sessionId>`; an `at` this version does not know lands at the chat's end. */
    private fun resolveAgent(request: DeepLinkRequest): DeepLinkOutcome {
        val ids = request.deepLink.pathSegments.drop(1).filter { segment -> segment.isNotEmpty() }
        if (ids.size != AGENT_IDS) {
            return DeepLinkOutcome.Rejected(reason = "an agent's link names a computer and a session")
        }
        val (macId, sessionId) = ids
        val anchor = request.deepLink.query(OttoDeepLinks.AT)?.toSessionAnchor()
        return above(SessionSharedRoute(macId = macId, sessionId = sessionId, anchor = anchor))
    }

    private fun above(route: Route): DeepLinkOutcome {
        return DeepLinkOutcome.Navigate(routes = listOf(HomeSharedRoute, route))
    }

    private fun String.toSessionAnchor(): SessionAnchor? {
        return when {
            this == "permission" -> SessionAnchor.Permission
            this == "screen" -> SessionAnchor.Screen
            this == "failure" -> SessionAnchor.Failure
            this == "result" -> SessionAnchor.Result
            startsWith(ASK_PREFIX) && length > ASK_PREFIX.length -> SessionAnchor.Ask(askId = removePrefix(ASK_PREFIX))
            else -> null
        }
    }

    private companion object {
        const val AGENT_IDS = 2
        const val ASK_PREFIX = "ask:"
    }
}
