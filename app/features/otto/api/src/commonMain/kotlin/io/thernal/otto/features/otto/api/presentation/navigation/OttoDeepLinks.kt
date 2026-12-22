package io.thernal.otto.features.otto.api.presentation.navigation

import io.thernal.otto.core.navigation.api.domain.DeepLinkBase
import io.thernal.otto.core.navigation.api.domain.buildDeepLinkUri

/**
 * The links Otto answers to, which the pushes and its messages carry. The routes of the manager
 * (`protocol/README.md` → Routes): `otto://agent/<macId>/<sessionId>?at=<point>` is an agent's chat and
 * `otto://otto?at=<messageId>` Otto's. The older `otto://task?id=<taskId>` and `otto://chat?profile=work` both open
 * the home.
 */
object OttoDeepLinks {
    const val SCHEME = "otto://"
    const val TASK_PAGE = "task"
    const val TASK_ID = "id"
    const val CHAT_PAGE = "chat"
    const val PROFILE = "profile"
    const val AGENT_PAGE = "agent"
    const val OTTO_PAGE = "otto"
    const val AT = "at"

    private val Base = DeepLinkBase(SCHEME)

    fun task(taskId: String): String {
        return buildDeepLinkUri(base = Base, page = TASK_PAGE, query = mapOf(TASK_ID to taskId))
    }

    /**
     * An agent's chat, at [at] when given (`ask:<askId>`, `permission`, …). The ids are the database's keys, which
     * need no escaping in a path.
     */
    fun agent(
        macId: String,
        sessionId: String,
        at: String? = null,
    ): String {
        val link = SCHEME + AGENT_PAGE + "/" + macId + "/" + sessionId
        return at?.let { point -> "$link?$AT=$point" } ?: link
    }

    /** [profile] is the wire's name: `personal` or `work`. */
    fun chat(profile: String): String {
        return buildDeepLinkUri(base = Base, page = CHAT_PAGE, query = mapOf(PROFILE to profile))
    }
}
