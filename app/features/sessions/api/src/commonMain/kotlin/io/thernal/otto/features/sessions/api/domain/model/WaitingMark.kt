package io.thernal.otto.features.sessions.api.domain.model

/** What the owner did with an agent that waits on them. */
enum class WaitingMark {
    /** Dealt with: it waits no more. */
    Done,

    /** Opened since it finished: it waits on, but is new no more. */
    Read,

    /** Put off: it waits behind the rest. */
    Later,
}
