package io.thernal.otto.core.protocol.reply

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What an agent said, found again on its terminal's screen, and the message its comments make. */
class ReplyLinesTest {
    private val lines = replyLines(
        """
        ## What I propose

        One table, `card_limits`, with a **row** for each change. The current limit is the newest row whose start is not in the future.
        - a row is never updated, only added
          1. who changed it

        ```sql
        create table a (
        );
        create table b (
        );
        ```
        See [the plan](docs/plan.md).
        | name | what |
        """.trimIndent(),
    )

    @Test
    fun `empty lines and fences are no lines, and the rest is as a terminal shows it`() {
        assertEquals(
            listOf(
                "What I propose",
                "One table, card_limits, with a row for each change. The current limit is the newest row whose start is not in the future.",
                "a row is never updated, only added",
                "who changed it",
                "create table a (",
                ");",
                "create table b (",
                ");",
                "See the plan.",
                "name what",
            ),
            lines.map { it.text },
        )
        assertEquals("- a row is never updated, only added", lines[2].raw)
    }

    @Test
    fun `a screen's rows are matched in order, the broken lines whole`() {
        val rows = listOf(
            "❯ what do you propose",
            "",
            "⏺ What I propose",
            "",
            "  One table, card_limits, with a row for each change. The current limit is the newest row whose",
            "  start is not in the",
            "  future.",
            "  - a row is never updated, only added",
            "    1. who changed it",
            "",
            "    create table a (",
            "    );",
            "    create table b (",
            "    );",
            "  See the plan.",
            "  │ name │ what │",
            "✻ Worked for 4s",
        )
        assertEquals(listOf(null, null, 0, null, 1, 1, 1, 2, 3, null, 4, 5, 6, 7, 8, 9, null), linesShown(rows, lines))
    }

    @Test
    fun `scrolled to the middle, a row that stands twice is the one beside its neighbours`() {
        assertEquals(listOf(5, 6), linesShown(listOf("    );", "    create table b ("), lines))
        assertEquals(listOf(6, 7), linesShown(listOf("    create table b (", "    );"), lines))
        assertEquals(
            listOf<Int?>(null, null),
            linesShown(listOf("future.", "  a row"), lines),
            "a few words are found only below the line they go on",
        )
    }

    @Test
    fun `a line cut by the screen's top is found, and words within a line elsewhere are not a part of it`() {
        assertEquals(
            listOf(1, 2),
            linesShown(
                listOf("  newest row whose start is not in the future.", "  - a row is never updated, only added"),
                lines,
            ),
        )
        assertEquals(
            listOf<Int?>(null, null),
            linesShown(listOf("❯ ok", "  newest row whose start is not in the future."), lines),
        )
    }

    @Test
    fun `the owner's words and the input are not the agent's, though it wrote the same`() {
        val said = replyLines("❯\n❯ ok\nOpus 5.6 is here")
        val rule = "─".repeat(40)
        assertEquals(
            listOf(1, null, null, null, null, null),
            linesShown(listOf("  ❯ ok", "❯ ok", rule, "❯ ", rule, "  Opus 5.6 is here"), said),
        )
    }

    @Test
    fun `a long session's screen is matched at once`() {
        val long = List(
            8_000,
        ) { ReplyLine("line $it of the session, with some words", "line $it of the session, with some words") }
        val rows = List(
            30,
        ) { "  line ${5_000 + it} of the session, with some words" } + List(20) { "  ⎿ a command's output, row $it" }
        linesShown(rows, long)
        val began = System.nanoTime()
        val shown = linesShown(rows, long)
        val ms = (System.nanoTime() - began) / 1_000_000
        assertEquals((5_000..5_029).toList() + List(20) { null }, shown)
        println("matched in $ms ms")
        assertTrue(ms < 100, "$ms ms")
    }

    @Test
    fun `the input is between the last two rules`() {
        val rule = "─".repeat(40)
        assertEquals(3, inputRow(listOf(rule, "text", "", rule, "❯ ", rule, "  Opus")))
        assertNull(inputRow(listOf("text", rule, "1. Yes")))
    }

    @Test
    fun `the message quotes each line with its comment, the owner's words first`() {
        val comments = listOf("## What I propose" to "Good.", "- a row" to "Why never? ")
        assertEquals(
            "On what you wrote:\n\n> ## What I propose\nGood.\n\n> - a row\nWhy never?",
            commentsMessage(comments),
        )
        assertEquals(
            "Start.\n\nOn what you wrote:\n\n> ## What I propose\nGood.",
            commentsMessage(comments.take(1), "Start. "),
        )
    }
}
