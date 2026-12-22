package io.thernal.otto.core.designsystem.components.thread

/** What a chat list draws: a [Line] as it is, or a turn's inner work as one [Fold] that opens to its [Fold.lines]. */
sealed interface ThreadPiece<out T> {
    val key: String

    data class Line<T>(
        val line: T,
        override val key: String,
    ) : ThreadPiece<T>

    /** [key] is its first line's, so it stays one fold as the turn goes on. */
    data class Fold<T>(
        val lines: List<T>,
        override val key: String,
    ) : ThreadPiece<T>
}
