package io.thernal.otto.core.protocol

import kotlin.test.Test
import kotlin.test.assertEquals

class ChatEventTest {
    @Test
    fun `a report is its state and its lines without the worker head`() {
        val text = "$WORKER finished its turn: done\n" +
            "- Design pages written\n" +
            "- main fast-forwarded and pushed\n" +
            "files: design/app/*.html\n" +
            "verified: ./gradlew test passed"

        val event = ChatEvent.of(text)

        assertEquals(
            ChatEvent.Report(
                state = "done",
                question = null,
                changed = listOf("Design pages written", "main fast-forwarded and pushed"),
                verified = "./gradlew test passed",
            ),
            event,
        )
    }

    @Test
    fun `a turn that ended still working with nothing to say is noise`() {
        assertEquals(ChatEvent.Noise, ChatEvent.of("$WORKER finished its turn: working\nverified: not said"))
        assertEquals(ChatEvent.Noise, ChatEvent.of("$WORKER finished its turn: working"))
    }

    @Test
    fun `a working report that asks or says what changed is kept`() {
        val event = ChatEvent.of("$WORKER finished its turn: question\nquestion: qa-1 or qa-2?\nverified: not said")

        assertEquals(
            ChatEvent.Report(state = "question", question = "qa-1 or qa-2?", changed = emptyList(), verified = null),
            event,
        )
    }

    @Test
    fun `a turn without a report is the worker's last message`() {
        val event = ChatEvent.of(
            "$WORKER finished its turn. Its last message:\n\n…the list is done.\n- **Inbox** goes.",
        )

        assertEquals(ChatEvent.LastMessage(text = "…the list is done.\n- **Inbox** goes."), event)
    }

    @Test
    fun `the other moments name the worker without its ids`() {
        assertEquals(ChatEvent.Moment(text = "Worker ended."), ChatEvent.of("$WORKER ended."))
        assertEquals(
            ChatEvent.Moment(text = "Worker asks the owner on the phone: Bash ./gradlew assembleDebug"),
            ChatEvent.of("$WORKER asks the owner on the phone: Bash ./gradlew assembleDebug\n--stacktrace"),
        )
        assertEquals(
            ChatEvent.Moment(text = "«Inbox screen» done — list and tests pass."),
            ChatEvent.of("«Inbox screen» done — list and tests pass.\nThe daemon closed the task."),
        )
    }

    private companion object {
        const val WORKER = "Worker 222ad208 in Artoo Feat Apply Design (222ad208-1da6-4eaf-917b-21d27e9bd452)"
    }
}
