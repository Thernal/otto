package io.thernal.otto.features.sessions.api.domain.model

/** What an agent does; [Asks], [Permission], [Stuck] and [Failed] need the owner. [Pending] waits on
 * something long that is not the owner; [Done] finished its work; [Idle] waits for a message. */
enum class SessionState {
    Working,
    Pending,
    Asks,
    Permission,
    Stuck,
    Idle,
    Done,
    Failed,
}
