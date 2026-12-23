package io.thernal.otto.desktop.home

/**
 * How many lines a trackpad's fingers went over a terminal, so that its text goes as far as they do. JediTerm takes a
 * line for every [PIXELS] of theirs, about half a line's height, and tells a program in the terminal the same: its text
 * ran twice as fast as the fingers.
 */
internal class TrackpadLines {
    private var isNotched = false
    private var at: Long? = null

    /** On the way to the next line, in pixels. */
    private var rest = 0.0

    /**
     * The lines of one event, negative toward older ones; `null` for a wheel with notches, whose every turn stays a
     * line. [precise] and [whole] are its rotation as the system tells it, and in full turns; [time] when it was.
     */
    fun lines(precise: Double, whole: Int, time: Long, lineHeight: Int): Int? {
        if (at?.let { last -> time - last <= PAUSE_MS } != true) {
            // A notch is a full turn at once; fingers begin with less than one.
            isNotched = whole != 0
            rest = 0.0
        }
        if (whole == 0 && precise != 0.0) isNotched = false
        at = time
        if (isNotched) return null
        rest += precise * PIXELS
        val lines = (rest / lineHeight.coerceAtLeast(1)).toInt()
        rest -= lines * lineHeight.coerceAtLeast(1)
        return lines
    }

    private companion object {
        /** Pixels in a full turn, as the JDK counts a trackpad's. */
        const val PIXELS = 10.0
        const val PAUSE_MS = 300L
    }
}
