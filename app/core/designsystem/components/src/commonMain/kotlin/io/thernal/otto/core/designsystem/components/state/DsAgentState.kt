package io.thernal.otto.core.designsystem.components.state

/**
 * An agent's state as the owner names it: it works, waits on something long that is not them ([Pending]), waits for them ([Asks], [Permission], [Stuck]), [Failed],
 * [Finished] (its turn is over and the owner has not looked yet), [Stopped] (it waits for the next
 * message), [Done], [Closed] — or its computer is [Offline]. Each is drawn with its colour and its mark, and always
 * with its word, which the caller gives.
 */
enum class DsAgentState { Working, Pending, Asks, Permission, Stuck, Failed, Finished, Stopped, Done, Closed, Offline }
