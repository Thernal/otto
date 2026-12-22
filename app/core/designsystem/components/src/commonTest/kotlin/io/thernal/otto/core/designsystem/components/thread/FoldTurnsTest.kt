package io.thernal.otto.core.designsystem.components.thread

import kotlin.test.Test
import kotlin.test.assertEquals

class FoldTurnsTest {
    private fun List<String>.folded(): List<ThreadPiece<String>> =
        foldTurns(isOwn = { it.startsWith("me") }, isAnswer = { it.startsWith("says") }, keyOf = { it })

    @Test
    fun `a turn keeps its last answer and folds the work before it`() {
        val pieces = listOf("me 1", "says a", "tool 1", "tool 2", "says b").folded()
        assertEquals(
            listOf(
                ThreadPiece.Line("me 1", "me 1"),
                ThreadPiece.Fold(listOf("says a", "tool 1", "tool 2"), "fold:says a"),
                ThreadPiece.Line("says b", "says b"),
            ),
            pieces,
        )
    }

    @Test
    fun `a turn that still runs is folded whole, under the same key as it grows`() {
        val running = listOf("me 1", "says a", "tool 1").folded()
        val later = listOf("me 1", "says a", "tool 1", "tool 2").folded()
        assertEquals(listOf("me 1", "fold:says a"), running.map { it.key })
        assertEquals(listOf("me 1", "fold:says a"), later.map { it.key })
        assertEquals(listOf("says a", "tool 1", "tool 2"), (later.last() as ThreadPiece.Fold).lines)
    }

    @Test
    fun `an answer alone is not folded, and each turn folds on its own`() {
        val pieces = listOf("says hi", "me 1", "tool 1", "says a", "me 2", "says b").folded()
        assertEquals(listOf("says hi", "me 1", "fold:tool 1", "says a", "me 2", "says b"), pieces.map { it.key })
    }

    private fun List<String>.steps(): List<ThreadPiece<String>> =
        foldSteps(isStep = { it.startsWith("tool") }, keyOf = { it })

    @Test
    fun `only a run of steps folds, and the words between them stay`() {
        val pieces = listOf("me 1", "says a", "tool 1", "tool 2", "says b", "tool 3", "says c").steps()
        assertEquals(
            listOf(
                ThreadPiece.Line("me 1", "me 1"),
                ThreadPiece.Line("says a", "says a"),
                ThreadPiece.Fold(listOf("tool 1", "tool 2"), "fold:tool 1"),
                ThreadPiece.Line("says b", "says b"),
                ThreadPiece.Fold(listOf("tool 3"), "fold:tool 3"),
                ThreadPiece.Line("says c", "says c"),
            ),
            pieces,
        )
    }

    @Test
    fun `a run that still grows keeps its key`() {
        val running = listOf("me 1", "tool 1").steps()
        val later = listOf("me 1", "tool 1", "tool 2").steps()
        assertEquals(listOf("me 1", "fold:tool 1"), running.map { it.key })
        assertEquals(listOf("me 1", "fold:tool 1"), later.map { it.key })
        assertEquals(listOf("tool 1", "tool 2"), (later.last() as ThreadPiece.Fold).lines)
    }
}
