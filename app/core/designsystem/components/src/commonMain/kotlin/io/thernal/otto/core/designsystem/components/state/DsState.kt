package io.thernal.otto.core.designsystem.components.state

/**
 * What a worker, a session or the Mac is doing, told by a shape: [Needs], [Failed] and [Finished] — a turn over that
 * the owner has not looked at yet — are the three with a disc. [Pending] waits on something long that is not the owner: a build, a CI run.
 */
enum class DsState { Needs, Working, Pending, Queued, Idle, Done, Failed, Offline, Stopped, Finished }
