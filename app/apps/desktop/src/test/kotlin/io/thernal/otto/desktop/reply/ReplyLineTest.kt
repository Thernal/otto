package io.thernal.otto.desktop.reply

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A reply's markdown as numbered lines, the line a terminal's row is of, and the message its comments make. */
class ReplyLineTest {
    private val lines = replyLines(
        listOf(
            "I read the two places first.",
            """
            ## What I propose

            One table, `card_limits`, with a **row** for each change. The current limit is the newest row whose start is not in the future.
            - a row is never updated, only added
              1. who changed it

            ```sql
            create table card_limits (

              id bigserial
            );
            ```
            See [the plan](docs/plan.md).
            """.trimIndent(),
        ),
    )

    @Test
    fun `empty lines and fences have no number, and each message has its sign`() {
        assertEquals(
            listOf(
                "● I read the two places first.",
                "● What I propose",
                "One table, card_limits, with a row for each change. The current limit is the newest row whose start is not in the future.",
                "- a row is never updated, only added",
                "  1. who changed it",
                "  create table card_limits (",
                "    id bigserial",
                "  );",
                "See the plan.",
            ),
            lines.map { line -> line.lead + line.spans().joinToString("") { it.text } },
        )
        assertEquals(listOf(1, 2, 3, 6, 7, 9), lines.indices.filter { lines[it].isApart }.map { it + 1 })
        assertEquals(ReplyKind.Code, lines[5].kind)
    }

    @Test
    fun `a terminal's row is found, whole or a part of a line it broke`() {
        assertEquals(2, lineShownAs("● What I propose", lines))
        assertEquals(4, lineShownAs("  - a row is never updated, only added   ", lines))
        assertEquals(3, lineShownAs("  newest row whose start is not in the future.", lines))
        assertEquals(8, lineShownAs("    );", lines))
        assertNull(lineShownAs("❯ something the owner said", lines))
        assertNull(lineShownAs("   ", lines))
    }

    @Test
    fun `the message quotes each line with its comment, the owner's words first`() {
        val comments = mapOf(4 to "Why never? ", 2 to "Good.", 6 to "  ")
        assertEquals(
            "On your last reply:\n\n> ## What I propose\nGood.\n\n> - a row is never updated, only added\nWhy never?",
            commentsMessage(lines, comments, listOf(4, 2, 6)),
        )
        assertTrue(commentsMessage(lines, comments, listOf(2), "Start with the table. ").startsWith("Start with the table.\n\nOn your last reply:\n\n> ##"))
    }
}
