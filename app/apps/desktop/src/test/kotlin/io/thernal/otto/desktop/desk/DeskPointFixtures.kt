package io.thernal.otto.desktop.desk

import io.thernal.otto.core.designsystem.components.state.DsState
import io.thernal.otto.core.protocol.AskDto
import io.thernal.otto.core.protocol.AskKind
import io.thernal.otto.core.protocol.AskQuestionDto
import io.thernal.otto.core.protocol.AskQuestionOptionDto
import io.thernal.otto.core.protocol.PointChoiceDto
import io.thernal.otto.core.protocol.PointDto

/** An agent at each kind of point, as the daemon writes them. */
object DeskPointFixtures {
    val base = DeskAgentsFixtures.desk.agents.agent(DeskAgentRef("m1", "d"))!!

    val ask = at(
        PointDto(
            kind = "ask",
            askId = "q1",
            excerpt = "Where should a question tap land?",
            choices = listOf(
                PointChoiceDto(label = "At the end of the chat"),
                PointChoiceDto(label = "At the question card", sub = "Scrolled to it, marked", isPick = true),
            ),
        ),
    )

    val permission = at(
        PointDto(
            kind = "permission",
            askId = "p1",
            command = "cargo test -p otto-daemon sessions",
            choices = listOf(PointChoiceDto(label = "Yes", isPick = true), PointChoiceDto(label = "No")),
        ),
    )

    val screen = at(
        PointDto(
            kind = "screen",
            excerpt = "New MCP server found: artoo\n❯ 1. Use all its servers\n  2. Use this server",
            choices = listOf(
                PointChoiceDto(label = "Use all its servers", keys = listOf("Enter")),
                PointChoiceDto(label = "Use this server", isPick = true, keys = listOf("Down", "Enter")),
            ),
            escKeys = listOf("Escape"),
        ),
    )

    val failure = at(
        PointDto(
            kind = "failure",
            excerpt = "API Error: 529 overloaded_error",
            choices = listOf(PointChoiceDto(label = "Start again", isPick = true), PointChoiceDto(label = "Close")),
        ),
        DsState.Failed,
    )

    val result = base.copy(state = DsState.Done, stateWord = "Done", line = "12 strings in en, az, ru")

    val questions = at(PointDto(kind = "ask", askId = "q2")).copy(
        ask = AskDto(
            kind = AskKind.Question,
            macId = "m1",
            mac = "Studio",
            sessionId = "d",
            accountId = "acc-personal",
            alias = "personal",
            project = "Otto mac",
            title = "Two questions",
            text = "",
            questions = listOf(
                AskQuestionDto(question = "Which branch?", options = listOf(AskQuestionOptionDto("main"), AskQuestionOptionDto("dev"))),
                AskQuestionDto(question = "Which model?", options = listOf(AskQuestionOptionDto("Opus"))),
            ),
            createdAt = 1,
            expiresAt = Long.MAX_VALUE,
        ),
    )

    private fun at(point: PointDto, state: DsState = DsState.Needs) =
        base.copy(point = point, state = state, stateWord = "Asks you", age = "2m")
}
