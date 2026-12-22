package io.thernal.otto.desktop.desk

import io.thernal.otto.core.protocol.ActionState
import io.thernal.otto.core.protocol.TaskState
import io.thernal.otto.desktop.board.Board
import kotlin.time.Instant

/**
 * How many things wait for the owner, for the menu-bar icon: the asks and the open action cards that have not
 * lapsed, and the tasks that wait for an answer. The same set the phone counts.
 */
internal fun Board.needsCount(now: Instant): Int {
    val nowMillis = now.toEpochMilliseconds()
    val asked = asks.values.count { it.answer == null && it.expiresAt > nowMillis }
    val cards = actions.values.count { it.state == ActionState.Open && it.expiresAt > nowMillis }
    val waiting = tasks.values.count { it.state == TaskState.Waiting }
    return asked + cards + waiting
}
