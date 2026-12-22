package io.thernal.otto.core.designsystem.components.ot.splash

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Where every part of the splash is at one moment, on a stage [STAGE_HEIGHT] high whose middle is at [STAGE_MIDDLE]. */
internal data class OtSplashFrame(
    val back: Card,
    val middle: Card,
    val front: Card,
    /** The eyes' marks, half as tall as they are open, from [eyesTop] down. */
    val leftEye: Mark,
    val rightEye: Mark,
    val eyesTop: Float,
    val eyesBottom: Float,
    /** The prompt: `>` and `_`. */
    val chevron: Mark,
    val caret: Mark,
    val name: Float,
) {
    data class Card(
        val x: Float,
        val y: Float,
        val scaleX: Float,
        val tilt: Float,
    )

    /** A mark on the turning head: how far from its middle, how narrow it is seen, and whether it is seen. */
    data class Mark(
        val x: Float,
        val scaleX: Float,
        val isShown: Boolean,
    )
}

/**
 * The splash the owner chose ("It turns to its work"), by the design's own numbers: until 320 ms Otto comes up over the
 * foot of the screen and its eyes find you, until 840 it goes straight up and its cards slosh into place, until 1260 it
 * turns to its work; from 1760, when the app is not ready yet, it works on and looks back once in 6.4 s.
 */
internal fun otSplashFrame(time: Float): OtSplashFrame {
    val loop = if (time < REST) {
        -1f
    } else {
        (time - REST) % LOOP
    }

    val peek = mix(from = 850f, to = 748f, part = spring(time = time, at = 0f, damping = 0.9f, stiffness = 17f))
    val found = ease(time = time, at = 190f, length = 130f)
    val y = mix(from = peek, to = UP, part = spring(time = time, at = 320f, damping = 0.7f, stiffness = 12f))
    val middleY = mix(
        from = peek,
        to = UP - MIDDLE_LIFT * OT_SPLASH_SCALE,
        part = spring(time = time, at = 350f, damping = 0.56f, stiffness = 12f),
    )
    val backY = mix(
        from = peek,
        to = UP - BACK_LIFT * OT_SPLASH_SCALE,
        part = spring(time = time, at = 376f, damping = 0.47f, stiffness = 12f),
    )
    val aside = -EYES_ASIDE * (1 - found)
    val lowered = -EYES_LIFT * found * (1 - ease(time = time, at = 620f, length = 180f))

    val isWaiting = loop >= 0
    val look = lookBack(time = time, loop = loop, after = 1500f)
    val lookLate = lookBack(time = time, loop = loop, after = 1550f)
    val blink = if (isWaiting) {
        hold(time = loop, from = 2500f, until = 2560f, soft = 50f)
    } else {
        0f
    }
    val turn = PI.toFloat() * (spring(time = time, at = 830f, damping = 0.9f, stiffness = 12f) - look)
    val turnLate = PI.toFloat() * (spring(time = time, at = 860f, damping = 0.9f, stiffness = 12f) - lookLate)
    val isBlinking = loop > CARET_FROM && loop < CARET_UNTIL
    val isCaretOff = isBlinking && (loop - CARET_FROM) % CARET_BEAT > CARET_ON
    val open = EYE_HALF * (1 - min(1f, blink))
    val sway = -TAIL_SWAY * sin(turnLate)

    return OtSplashFrame(
        back = OtSplashFrame.Card(x = STAGE_MIDDLE + sway * 1.6f, y = backY, scaleX = 1f, tilt = 0f),
        middle = OtSplashFrame.Card(x = STAGE_MIDDLE + sway, y = middleY, scaleX = 1f, tilt = 0f),
        front = OtSplashFrame.Card(
            x = STAGE_MIDDLE,
            y = y,
            scaleX = 1 - 0.05f * abs(sin(turn)),
            tilt = 1.5f * sin(turn),
        ),
        leftEye = mark(turn = turn, x = -10f, aside = aside),
        rightEye = mark(turn = turn, x = 10f, aside = aside),
        eyesTop = lowered - open,
        eyesBottom = lowered + open + 0.01f,
        chevron = mark(turn = turn - PI.toFloat(), x = -8.1f),
        caret = mark(turn = turn - PI.toFloat(), x = 7.6f).let { caret ->
            caret.copy(isShown = caret.isShown && !isCaretOff)
        },
        name = ease(time = time, at = 830f, length = 300f),
    )
}

/** Over its shoulder at you [after] so long in a [loop] of its work, and back to it; nothing before the first loop. */
private fun lookBack(
    time: Float,
    loop: Float,
    after: Float,
): Float {
    if (loop < 0) {
        return 0f
    }
    val from = time - loop + after
    val there = spring(time = time, at = from, damping = 0.9f, stiffness = 8.5f)
    val back = spring(time = time, at = from + LOOKS_FOR, damping = 0.9f, stiffness = 8.5f)
    return there * (1 - back)
}

/** A place on a head turned by [turn]: it slides to the edge, gets narrow, and is gone behind it. [x]: seen from the front. */
private fun mark(
    turn: Float,
    x: Float,
    aside: Float = 0f,
): OtSplashFrame.Mark {
    val rest = asin(x / HEAD)
    val facing = cos(turn + rest)
    val narrow = if (facing > EDGE) {
        facing / cos(rest)
    } else {
        0f
    }
    return OtSplashFrame.Mark(x = HEAD * sin(turn + rest) + aside * narrow, scaleX = narrow, isShown = narrow > 0)
}

/** A damped spring let go at [at]: 0 before, 1 at rest. */
private fun spring(
    time: Float,
    at: Float,
    damping: Float,
    stiffness: Float,
): Float {
    val seconds = (time - at) / SECOND
    if (seconds <= 0) {
        return 0f
    }
    val swing = stiffness * sqrt(1 - damping * damping)
    return 1 - exp(-damping * stiffness * seconds) *
        (cos(swing * seconds) + damping * stiffness / swing * sin(swing * seconds))
}

internal fun soft(part: Float): Float {
    val p = max(0f, min(1f, part))
    return p * p * (SMOOTH - 2 * p)
}

private fun ease(
    time: Float,
    at: Float,
    length: Float,
): Float = soft((time - at) / length)

/** 1 between [from] and [until], with soft ends. */
private fun hold(
    time: Float,
    from: Float,
    until: Float,
    soft: Float,
): Float = soft((time - from) / soft) * (1 - soft((time - until) / soft))

private fun mix(
    from: Float,
    to: Float,
    part: Float,
): Float = from + (to - from) * part

internal const val STAGE_HEIGHT = 780f
internal const val STAGE_MIDDLE = 180f

/** How much larger the mark stands than its drawing. */
internal const val OT_SPLASH_SCALE = 1.95f

/** The whole picture has been seen: the app may come. */
internal const val OT_SPLASH_SEEN = 1660f

/** All is still from here, until it works on because the app is not ready. */
internal const val OT_SPLASH_REST = 1759f

private const val REST = 1760f
private const val LOOP = 6400f
private const val UP = 345f
private const val HEAD = 34f

/** How far the cards behind show over the front one at rest. */
private const val MIDDLE_LIFT = 19f
private const val BACK_LIFT = 27f

/** The eyes: looking aside as they come up, lifted to you once they found you, and half an eye's height. */
private const val EYES_ASIDE = 7f
private const val EYES_LIFT = 3f
private const val EYE_HALF = 6f

/** How far the cards behind swing as the head turns. */
private const val TAIL_SWAY = 3f

/** A mark seen narrower than this is behind the edge. */
private const val EDGE = 0.04f

/** How long it looks at you. */
private const val LOOKS_FOR = 1800f

/** When the caret blinks while Otto works on, its beat, and how long it is lit in one. */
private const val CARET_FROM = 4500f
private const val CARET_UNTIL = 5700f
private const val CARET_BEAT = 600f
private const val CARET_ON = 360f

private const val SECOND = 1000f

/** Smoothstep's own number. */
private const val SMOOTH = 3f
