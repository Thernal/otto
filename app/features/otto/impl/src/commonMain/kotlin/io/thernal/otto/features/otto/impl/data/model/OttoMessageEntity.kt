package io.thernal.otto.features.otto.impl.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import io.thernal.otto.core.protocol.ChatRole
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery

/**
 * A message of the chat, kept on the phone for good; [id] is its id in Otto's archive — time-ordered — or, while it
 * is the phone's own and unsent, one the phone made. [taskId] is the thread it is in, [aboutTaskId] the task it is
 * about, also in the main chat. A message that hands the owner a file has the `file…` columns, all or none.
 * The `replyTo…` columns are the message it answers, all null for a plain one. [profile] is the main chat's profile it
 * belongs to — `work`, or null for the personal one and for a thread's message. [say] is the wire's `say` as JSON,
 * null for a plain message. [macId] is the computer whose Otto the message is with; null for one kept before the phone
 * told the managers apart, which every manager's chat shows. [actionId] is an older Otto's, no longer written or read.
 */
@Entity(tableName = "otto_message", indices = [Index("taskId"), Index("createdAt")])
data class OttoMessageEntity(
    @PrimaryKey val id: String,
    val role: ChatRole,
    val text: String,
    val taskId: String?,
    val source: String?,
    val createdAt: Long,
    val delivery: OttoDelivery,
    val actionId: String? = null,
    val aboutTaskId: String? = null,
    val fileId: String? = null,
    val fileName: String? = null,
    val fileMime: String? = null,
    val fileSize: Long? = null,
    val fileTitle: String? = null,
    val filePath: String? = null,
    val replyToId: String? = null,
    val replyToText: String? = null,
    val replyToAuthor: String? = null,
    val replyToTaskId: String? = null,
    val profile: String? = null,
    val say: String? = null,
    val macId: String? = null,
)
