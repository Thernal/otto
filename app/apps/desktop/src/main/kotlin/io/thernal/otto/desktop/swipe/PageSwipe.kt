package io.thernal.otto.desktop.swipe

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The page's swipe between the trackpad and the window. The trackpad's side ([hear]) is on the system's own thread and
 * must say at once whose a step is, so the window writes ahead where a swipe may go ([reach]); what the page does comes
 * to it as [moves].
 */
class PageSwipe(
    val isMotionReduced: () -> Boolean = { false },
    onTick: () -> Unit = {},
) {
    @Volatile
    var reach = SwipeReach()

    private val steps = SwipeSteps(
        canGo = { isBack -> if (isBack) reach.canGoBack else reach.canGoForward },
        onTick = onTick,
    )
    private val channel = Channel<SwipeMove>(Channel.UNLIMITED)
    val moves: Flow<SwipeMove> = channel.receiveAsFlow()

    /** Whether a new swipe is over the page; one under way stays the page's wherever the pointer is. */
    private var isOver = false

    /** Hears [step] at a point counted from the window's bottom left; whether it is the page's and nothing else's. */
    fun hear(
        step: ScrollStep,
        x: Float,
        fromBottom: Float,
    ): Boolean {
        if (step.phase == ScrollPhase.Began) isOver = reach.isUnder(x = x, fromBottom = fromBottom)
        if (!isOver) return false
        val move = steps.hear(step)
        if (move == SwipeMove.Pass) return false
        if (move != SwipeMove.Hold) channel.trySend(move)
        return true
    }
}
