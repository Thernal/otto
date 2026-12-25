package io.thernal.otto.desktop.reply

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** What an agent said, found again on its terminal's screen, and the message its comments make. */
class ReplyLineTest {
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
        assertEquals(listOf<Int?>(null, null), linesShown(listOf("future.", "  a row"), lines), "a few words are found only below the line they go on")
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
        assertEquals("On your last reply:\n\n> ## What I propose\nGood.\n\n> - a row\nWhy never?", commentsMessage(comments))
        assertEquals("Start.\n\nOn your last reply:\n\n> ## What I propose\nGood.", commentsMessage(comments.take(1), "Start. "))
    }
}
