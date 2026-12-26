package io.thernal.otto.features.asks.impl.presentation.notification.mapper

import io.thernal.otto.core.protocol.InboxKind
import io.thernal.otto.core.protocol.PushDto
import io.thernal.otto.core.protocol.PushKind
import io.thernal.otto.features.otto.api.presentation.navigation.OttoDeepLinks

/**
 * The chat a push is about, the tag of its notification: a chat shows one notification, the newest. An agent's chat is
 * its session; Otto's are a task's thread or a profile's main chat. A person's are their request's or their own page's,
 * by its route. A push that names none is its own.
 */
internal fun PushDto.chatKey(): String {
    route?.takeIf { landing -> PEOPLE_ROUTES.any(landing::startsWith) }?.let { landing -> return landing }
    if (isOtto()) {
        val main = OTTO_MAIN + (profile?.takeIf(String::isNotBlank) ?: PERSONAL)
        return OTTO_CHAT + (taskId?.takeIf(String::isNotBlank) ?: main)
    }
    val session = sessionId?.takeIf(String::isNotBlank) ?: routeSession()
    return session?.let { id -> AGENT_CHAT + id } ?: id
}

private fun PushDto.isOtto(): Boolean {
    if (inboxKind == InboxKind.Otto) {
        return true
    }
    // Otto's own failure lands in its chat.
    val landing = route ?: return false
    return kind == PushKind.Inbox && landing.startsWith(OttoDeepLinks.SCHEME) && !landing.startsWith(AGENT_ROUTE)
}

/** The session of an agent's route, `otto://agent/{macId}/{sessionId}?at=…`. */
private fun PushDto.routeSession(): String? {
    val rest = route?.takeIf { landing -> landing.startsWith(AGENT_ROUTE) }?.removePrefix(AGENT_ROUTE) ?: return null
    return rest.substringBefore(delimiter = "?")
        .split("/")
        .takeIf { parts -> parts.size == 2 }
        ?.last()
        ?.takeIf(String::isNotBlank)
}

private const val AGENT_ROUTE = OttoDeepLinks.SCHEME + OttoDeepLinks.AGENT_PAGE + "/"
private const val AGENT_CHAT = "agent:"
private const val OTTO_CHAT = "otto:"
private const val OTTO_MAIN = "main:"
private const val PERSONAL = "personal"
private val PEOPLE_ROUTES = listOf(OttoDeepLinks.SCHEME + "request/", OttoDeepLinks.SCHEME + "person/")
