package io.thernal.otto.features.otto.api.domain.model

/**
 * A local Otto — a computer's own, whose chat never leaves it: what the rest of the app may show of it, its state
 * alone. [Waiting] is on a permission asked at that computer's terminal.
 */
enum class OttoSharedLocal {
    Starting,
    Idle,
    Working,
    Waiting,
    Stopped,
}
