package io.thernal.otto.features.asks.impl.presentation.notification.mapper

import io.thernal.otto.core.protocol.AskKind
import io.thernal.otto.core.protocol.AskOptionDto
import io.thernal.otto.core.protocol.InboxKind
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.PushDto
import io.thernal.otto.core.protocol.PushKind
import io.thernal.otto.features.asks.impl.presentation.notification.model.NoticeActions
import io.thernal.otto.features.asks.impl.presentation.notification.model.NoticeChannel
import io.thernal.otto.features.asks.impl.presentation.notification.model.PushNotice
import io.thernal.otto.features.otto.api.presentation.navigation.OttoDeepLinks
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer

/**
 * The notification a push makes; `null` for one this feature shows nothing for: a closed ask, a command's result,
 * and a session's message without a route, which is firebase-kit's.
 */
internal fun PushDto.toPushNotice(): PushNotice? {
    return when (kind) {
        PushKind.Ask -> notice(channel = NoticeChannel.NeedsYou, actions = askActions())
        PushKind.Action -> notice(channel = NoticeChannel.Otto, actions = NoticeActions.None)
        PushKind.Inbox -> inboxNotice()
        PushKind.AskClosed, PushKind.Result -> null
    }
}

/** [channel], unless the push is quiet. */
private fun PushDto.notice(
    channel: NoticeChannel,
    actions: NoticeActions,
): PushNotice {
    val isQuiet = quiet == QUIET
    return PushNotice(
        channel = if (isQuiet) {
            NoticeChannel.Quiet
        } else {
            channel
        },
        link = tapLink(),
        actions = actions,
    )
}

private fun PushDto.inboxNotice(): PushNotice? {
    if (inboxKind == InboxKind.Otto) {
        return notice(channel = NoticeChannel.Otto, actions = NoticeActions.None)
    }
    val landing = route?.takeIf { route -> route.startsWith(OttoDeepLinks.SCHEME) } ?: return null
    if (!landing.startsWith(AGENT_LINK)) {
        // Otto's own failure: its chat's, with no key of its own.
        return notice(channel = NoticeChannel.Otto, actions = NoticeActions.None)
    }
    val point = landing.substringAfter(delimiter = AT_QUERY, missingDelimiterValue = "")
    val channel = if (point.isEmpty()) {
        NoticeChannel.Agents
    } else {
        NoticeChannel.NeedsYou
    }
    return notice(channel = channel, actions = agentActions(point = point))
}

private fun PushDto.agentActions(point: String): NoticeActions {
    val macId = macId
    val sessionId = sessionId
    val canStartAgain = inboxKind == InboxKind.Failure && point == FAILURE_POINT
    return if (canStartAgain && macId != null && sessionId != null) {
        NoticeActions.OpenOrStartAgain(macId = macId, sessionId = sessionId)
    } else {
        NoticeActions.Open
    }
}

private fun PushDto.askActions(): NoticeActions {
    return when (askKind) {
        AskKind.Text -> NoticeActions.Reply

        AskKind.Choice -> NoticeActions.Choices(options = decodedOptions().take(ACTIONS_MAX))

        AskKind.Question -> {
            // More options than keys, or several questions: answered in the app.
            val fitting = decodedOptions().takeIf { options -> options.size <= ACTIONS_MAX }.orEmpty()
            NoticeActions.Question(
                options = fitting,
                hasOwnAnswer = fitting.isNotEmpty() && fitting.size < ACTIONS_MAX,
            )
        }

        AskKind.Permission, null -> NoticeActions.Permission
    }
}

/**
 * The push's route; without one, as before routes: an ask's own point in the chat of the agent that asks, else its
 * task's link, else its profile's chat.
 */
private fun PushDto.tapLink(): String? {
    val landing = route?.takeIf { route -> route.startsWith(OttoDeepLinks.SCHEME) }
    return landing
        ?: askLink()
        ?: taskId?.let { taskId -> OttoDeepLinks.task(taskId = taskId) }
        ?: profile?.takeIf { profile -> profile.isNotBlank() }?.let { profile -> OttoDeepLinks.chat(profile = profile) }
}

/** An ask from a daemon that sends no route still names its computer and session: their chat, at the ask. */
private fun PushDto.askLink(): String? {
    val macId = macId?.takeIf { id -> id.isNotBlank() }
    val sessionId = sessionId?.takeIf { id -> id.isNotBlank() }
    if (kind != PushKind.Ask || route != null || macId == null || sessionId == null) {
        return null
    }
    return OttoDeepLinks.agent(macId = macId, sessionId = sessionId, at = ASK_POINT + id)
}

/** A choice's or a question's options; none when the push's JSON is not the computer's. */
private fun PushDto.decodedOptions(): List<AskOptionDto> {
    val options = options ?: return emptyList()
    return try {
        ProtocolJson.decodeFromString(deserializer = ListSerializer(AskOptionDto.serializer()), string = options)
    } catch (@Suppress("SwallowedException") malformed: SerializationException) {
        emptyList()
    }
}

/** A notification's keys at most. */
internal const val ACTIONS_MAX = 3
private const val QUIET = "true"
private const val AGENT_LINK = OttoDeepLinks.SCHEME + OttoDeepLinks.AGENT_PAGE + "/"
private const val AT_QUERY = "?" + OttoDeepLinks.AT + "="
private const val FAILURE_POINT = "failure"
private const val ASK_POINT = "ask:"
