package io.thernal.otto.core.designsystem.components.thread

/**
 * A chat's lines, oldest first, with each turn's inner work folded, as Claude's own apps fold it: the owner's lines
 * stay, and of what follows each, only the last answer — the tool calls and the words between them become one
 * [ThreadPiece.Fold]. A turn that still runs, or ended on a tool call, is folded whole. [isOwn] tells the owner's
 * lines, [isAnswer] the agent's words, [keyOf] a line's key.
 */
fun <T> List<T>.foldTurns(
    isOwn: (T) -> Boolean,
    isAnswer: (T) -> Boolean,
    keyOf: (T) -> String,
): List<ThreadPiece<T>> {
    val pieces = mutableListOf<ThreadPiece<T>>()
    val turn = mutableListOf<T>()

    fun endTurn() {
        if (turn.isEmpty()) {
            return
        }
        val answer = turn.last().takeIf(isAnswer)
        val work = if (answer == null) {
            turn.toList()
        } else {
            turn.dropLast(1)
        }
        if (work.isNotEmpty()) {
            pieces += ThreadPiece.Fold(lines = work, key = FOLD_PREFIX + keyOf(work.first()))
        }
        if (answer != null) {
            pieces += ThreadPiece.Line(line = answer, key = keyOf(answer))
        }
        turn.clear()
    }

    forEach { line ->
        if (isOwn(line)) {
            endTurn()
            pieces += ThreadPiece.Line(line = line, key = keyOf(line))
        } else {
            turn += line
        }
    }
    endTurn()
    return pieces
}

/**
 * A chat's lines, oldest first, with each run of steps — the tool calls one after another — folded into one
 * [ThreadPiece.Fold], keyed by its first step so it keeps its key as it grows; every other line, the owner's and the
 * agent's words, stays in sight. [isStep] tells a step, [keyOf] a line's key.
 */
fun <T> List<T>.foldSteps(
    isStep: (T) -> Boolean,
    keyOf: (T) -> String,
): List<ThreadPiece<T>> {
    val pieces = mutableListOf<ThreadPiece<T>>()
    val steps = mutableListOf<T>()

    fun endSteps() {
        if (steps.isNotEmpty()) {
            pieces += ThreadPiece.Fold(lines = steps.toList(), key = FOLD_PREFIX + keyOf(steps.first()))
            steps.clear()
        }
    }

    forEach { line ->
        if (isStep(line)) {
            steps += line
        } else {
            endSteps()
            pieces += ThreadPiece.Line(line = line, key = keyOf(line))
        }
    }
    endSteps()
    return pieces
}

private const val FOLD_PREFIX = "fold:"
