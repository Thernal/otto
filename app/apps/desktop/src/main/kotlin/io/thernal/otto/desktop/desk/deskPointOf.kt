package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.PointChoiceDto

/**
 * The point [agent] stands at, or `null` while it waits for nothing and has no result to show. [answered] is how many
 * of an ask's several questions were answered: the next one is the point.
 */
internal fun deskPointOf(
    agent: DeskAgentItem,
    answered: Int = 0,
): DeskPoint? {
    val point = agent.point
    return when (point?.kind) {
        "ask" -> askPoint(agent.ask, answered, point.choices, point.excerpt)
        "permission" -> DeskPoint(
            kind = DeskPointKind.Permission,
            title = "Run ${point.command?.lineSequence()?.first() ?: "it"}?",
            code = point.command,
            choices = point.choices,
        )
        "screen" -> DeskPoint(
            kind = DeskPointKind.Screen,
            title = listOf("Stuck at a menu", agent.age).filter { it.isNotEmpty() }.joinToString(" · "),
            code = point.excerpt,
            choices = point.choices,
        )
        "failure" -> DeskPoint(
            kind = DeskPointKind.Failure,
            title = listOf("Ended", agent.age).filter { it.isNotEmpty() }.joinToString(" · "),
            code = point.excerpt,
            keys = point.choices.map { it.label },
        )
        else -> if (agent.state == DsState.Done) {
            DeskPoint(
                kind = DeskPointKind.Result,
                title = "Done",
                text = agent.line.takeIf { it.isNotBlank() },
                keys = listOf(CLOSE_KEY),
            )
        } else {
            null
        }
    }
}

/** One question's choices come with the point; several are asked one by one from the ask. */
private fun askPoint(
    ask: AskDto?,
    answered: Int,
    choices: List<PointChoiceDto>,
    excerpt: String?,
): DeskPoint {
    val questions = ask?.questions.orEmpty()
    val question = questions.getOrNull(answered)
    val title = question?.question ?: excerpt ?: ask?.title ?: "It asks you"
    if (questions.size <= 1) {
        return DeskPoint(kind = DeskPointKind.Ask, title = title, choices = choices)
    }
    return DeskPoint(
        kind = DeskPointKind.Ask,
        title = title,
        text = "Question ${answered + 1} of ${questions.size}",
        choices = question?.takeIf { !it.isMultiSelect }?.options.orEmpty()
            .map { PointChoiceDto(label = it.label, sub = it.description) },
    )
}

/** The key under a result and a failure that closes the agent. */
internal const val CLOSE_KEY = "Close"
