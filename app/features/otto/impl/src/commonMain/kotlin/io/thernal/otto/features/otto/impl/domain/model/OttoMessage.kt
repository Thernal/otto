package io.thernal.otto.features.otto.impl.domain.model

/**
 * A message of the chat with Otto; [id] is its id in Otto's archive on the Mac, or the phone's own while unsent.
 * [taskId] is the thread it is in; [aboutTaskId] the task it is about, also in the main chat — [aboutTask] is either. [replyTo] is what an owner's message answers. [profile] is the main chat it belongs to;
 * [say] draws it as a title with its description, [text] without one. [macId] is the computer whose Otto it is with;
 * null for one from before the phone told the managers apart.
 */
data class OttoMessage(
    val id: String,
    val role: OttoRole,
    val text: String,
    val taskId: String?,
    val source: String?,
    val createdAt: Long,
    val delivery: OttoDelivery,
    val actionId: String?,
    val aboutTaskId: String? = null,
    val file: OttoFile? = null,
    val replyTo: OttoReply? = null,
    val profile: OttoProfile = OttoProfile.Personal,
    val say: OttoSay? = null,
    val macId: String? = null,
) {
    val aboutTask: String?
        get() = aboutTaskId ?: taskId

    /** Otto asks the owner something with keys to answer it: while it is the newest word, the owner is waited on. */
    val isAsking: Boolean
        get() = role == OttoRole.Assistant && !say?.keys.isNullOrEmpty()
}
