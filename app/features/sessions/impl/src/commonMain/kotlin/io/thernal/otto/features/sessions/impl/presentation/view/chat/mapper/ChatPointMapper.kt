package io.thernal.otto.features.sessions.impl.presentation.view.chat.mapper

import io.thernal.otto.features.sessions.api.domain.model.AgentPoint
import io.thernal.otto.features.sessions.api.domain.model.AgentPointKind
import io.thernal.otto.features.sessions.api.domain.model.SessionState
import io.thernal.otto.features.sessions.api.presentation.navigation.SessionAnchor
import io.thernal.otto.features.sessions.impl.presentation.view.chat.contract.ChatState
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAgent
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAsk
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatAskKind
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPoint
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPointChoice
import io.thernal.otto.features.sessions.impl.presentation.view.chat.model.ChatPointKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

/**
 * Whether what the agent waits for is answered through its open ask. A stuck screen is not: only keys move it.
 */
internal fun ChatState.isAnsweredByAsk(): Boolean {
    return ask != null && agent?.state != SessionState.Stuck
}

/** The point the chat shows now: the open ask, else what the agent's state says; `null` while it just works. */
internal fun ChatState.toChatPoint(): ChatPoint? {
    val open = ask
    val point = if (open != null && isAnsweredByAsk()) {
        open.toChatPoint(step = answers.size, askPoint = agent?.point)
    } else {
        agent?.toChatPoint()
    }
    return point?.copy(isLanded = anchor.isAt(point = point, askId = open?.id ?: agent?.point?.askId))
}

private fun ChatAsk.toChatPoint(
    step: Int,
    askPoint: AgentPoint?,
): ChatPoint {
    return when (kind) {
        ChatAskKind.Question -> toQuestionPoint(step = step, askPoint = askPoint)

        ChatAskKind.Permission -> ChatPoint(
            key = id,
            kind = ChatPointKind.Permission,
            title = title,
            text = text,
            isCode = true,
            // The computer sends Allow first; it is the one picked when Otto picks none.
            choices = options.map { option ->
                ChatPointChoice(id = option.id, label = option.label, isPick = askPoint.picks(option.label))
            }.toImmutableList(),
        )

        ChatAskKind.Choice -> ChatPoint(
            key = id,
            kind = ChatPointKind.Choice,
            title = title,
            text = text,
            choices = options.map { option ->
                ChatPointChoice(id = option.id, label = option.label, isPick = askPoint.picks(option.label))
            }.toImmutableList(),
        )

        ChatAskKind.Reply -> ChatPoint(key = id, kind = ChatPointKind.Reply, title = title, text = text)
    }
}

private fun ChatAsk.toQuestionPoint(
    step: Int,
    askPoint: AgentPoint?,
): ChatPoint {
    val question = questions.getOrNull(step)
    return ChatPoint(
        key = "$id#$step",
        kind = ChatPointKind.Question,
        title = question?.question ?: title,
        text = question?.header,
        choices = question?.options.orEmpty().map { option ->
            ChatPointChoice(
                id = option.label,
                label = option.label,
                detail = option.description,
                isPick = askPoint.picks(option.label),
            )
        }
            .toImmutableList(),
        isMultiSelect = question?.isMultiSelect == true,
        step = step,
        count = questions.size,
    )
}

private fun AgentPoint?.picks(label: String): Boolean {
    return this?.choices.orEmpty().any { choice -> choice.isPick && choice.label == label }
}

private fun ChatAgent.toChatPoint(): ChatPoint? {
    val key = "$state:$since"
    val choices = point.toChoices()
    return when (state) {
        SessionState.Asks -> ChatPoint(
            key = key,
            kind = ChatPointKind.Question,
            title = about ?: lastLine,
            choices = choices,
        )

        SessionState.Permission -> ChatPoint(
            key = key,
            kind = ChatPointKind.Permission,
            text = point?.command,
            isCode = true,
            choices = choices,
        )

        SessionState.Stuck -> {
            val screen = point?.takeIf { it.kind == AgentPointKind.Screen }
            ChatPoint(
                key = key,
                kind = ChatPointKind.Screen,
                title = screen?.excerpt?.lineSequence()?.firstOrNull { line -> line.isNotBlank() }?.trim(),
                text = screen?.excerpt,
                isCode = true,
                choices = choices,
                escapeKeys = screen?.escKeys?.takeIf { keys -> keys.isNotEmpty() }?.joinToString(separator = " "),
                time = sinceTime,
            )
        }

        SessionState.Failed -> ChatPoint(
            key = key,
            kind = ChatPointKind.Failure,
            text = point?.excerpt ?: lastLine,
            isCode = true,
            choices = choices,
            time = sinceTime,
        )

        SessionState.Done -> ChatPoint(key = key, kind = ChatPointKind.Done, text = lastLine)

        SessionState.Working, SessionState.Pending, SessionState.Idle -> null
    }
}

private fun AgentPoint?.toChoices(): ImmutableList<ChatPointChoice> {
    return this?.choices.orEmpty().map { choice ->
        ChatPointChoice(id = choice.label, label = choice.label, detail = choice.sub, isPick = choice.isPick)
    }
        .toImmutableList()
}

private fun SessionAnchor?.isAt(
    point: ChatPoint,
    askId: String?,
): Boolean {
    return when (this) {
        is SessionAnchor.Ask -> this.askId == askId
        SessionAnchor.Permission -> point.kind == ChatPointKind.Permission
        SessionAnchor.Screen -> point.kind == ChatPointKind.Screen
        SessionAnchor.Failure -> point.kind == ChatPointKind.Failure
        SessionAnchor.Result -> point.kind == ChatPointKind.Done
        null -> false
    }
}
