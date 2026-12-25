package io.thernal.otto.desktop.swipe

import kotlin.math.abs
import kotlin.math.sign

/**
 * Two fingers sideways as the way back and forward, by Artoo's rules: the first points decide whether a swipe is the
 * page's or a scroll, and it stays that to its end; past [POINT], or on a flick from half the way, letting go goes.
 * Used from one thread. [onTick] is the trackpad's tick, once where letting go begins to count.
 */
internal class SwipeSteps(
    private val canGo: (isBack: Boolean) -> Boolean,
    private val onTick: () -> Unit = {},
) {
    private var isOpen = false
    private var isMomentumOurs = false
    private var sumX = 0f
    private var sumY = 0f

    /** 1 back, -1 forward, 0 while no pull is under way. */
    private var way = 0f
    private var travel = 0f
    private var last = 0f

    fun hear(step: ScrollStep): SwipeMove {
        return when (step.phase) {
            ScrollPhase.Began -> {
                val left = letGo()
                isOpen = true
                isMomentumOurs = false
                sumX = 0f
                sumY = 0f
                left ?: decide(step)
            }
            ScrollPhase.Moved -> if (way == 0f) decide(step) else pull(step)
            ScrollPhase.Ended -> end(isCancelled = false)
            ScrollPhase.Cancelled -> end(isCancelled = true)
            ScrollPhase.Momentum -> if (isMomentumOurs) SwipeMove.Hold else SwipeMove.Pass
            ScrollPhase.Wheel -> SwipeMove.Pass
        }
    }

    private fun decide(step: ScrollStep): SwipeMove {
        if (!isOpen) return SwipeMove.Pass
        sumX += step.dx
        sumY += step.dy
        if (maxOf(abs(sumX), abs(sumY)) < DECIDE) return SwipeMove.Pass
        isOpen = false
        if (abs(sumY) >= abs(sumX) || !canGo(sumX > 0f)) return SwipeMove.Pass
        way = sign(sumX)
        travel = 0f
        return pull(step.copy(dx = sumX))
    }

    private fun pull(step: ScrollStep): SwipeMove {
        val before = travel
        last = step.dx * way
        travel = (travel + last).coerceAtLeast(0f)
        if (before < POINT && travel >= POINT) onTick()
        return SwipeMove.Pull(travel * way)
    }

    private fun end(isCancelled: Boolean): SwipeMove {
        isOpen = false
        if (way == 0f) return SwipeMove.Pass
        val isFlick = last >= FLICK && travel >= POINT / 2
        if (isCancelled || (travel < POINT && !isFlick)) return letGo() ?: SwipeMove.Pass
        if (travel < POINT) onTick()
        val isBack = way > 0f
        val pulled = travel * way
        way = 0f
        isMomentumOurs = true
        return SwipeMove.Go(isBack = isBack, travel = pulled)
    }

    /** Ends the pull under way, if there is one, with nowhere gone. */
    private fun letGo(): SwipeMove? {
        if (way == 0f) return null
        val pulled = travel * way
        way = 0f
        isMomentumOurs = true
        return SwipeMove.Return(pulled)
    }

    companion object {
        /** The travel past which letting go goes. */
        const val POINT = 120f

        /** The travel that decides whose the swipe is. */
        private const val DECIDE = 6f

        /** A last step this long is a flick. */
        private const val FLICK = 18f
    }
}
