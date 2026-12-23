package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.ChatEntryDto
import io.thernal.otto.core.protocol.ChatRole
import io.thernal.otto.core.protocol.InboxMessageDto
import io.thernal.otto.core.protocol.ReplyToDto
import io.thernal.otto.features.otto.api.domain.model.OttoHandedFile
import io.thernal.otto.features.otto.impl.data.model.OttoMessageEntity
import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import io.thernal.otto.features.otto.impl.domain.model.OttoFile
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoReply
import io.thernal.otto.features.otto.impl.domain.model.OttoReplyAuthor
import io.thernal.otto.features.otto.impl.domain.model.OttoRole

/** Keyed by its id in Otto's archive, so the history fetched later finds it; [key] (its inbox node's) else. */
internal fun InboxMessageDto.toOttoMessageEntity(key: String): OttoMessageEntity {
    return OttoMessageEntity(
        id = messageId ?: key,
        role = role ?: ChatRole.Assistant,
        text = text,
        taskId = taskId,
        source = null,
        createdAt = createdAt,
        delivery = OttoDelivery.Delivered,
        actionId = actionId,
        aboutTaskId = aboutTaskId,
        fileId = file?.fileId,
        fileName = file?.name,
        fileMime = file?.mime,
        fileSize = file?.size,
        fileTitle = file?.title,
        filePath = file?.path,
        profile = profile.toStoredProfile(),
        say = say?.toStoredSay(),
        macId = macId,
    ).withReplyTo(replyTo)
}

internal fun ChatEntryDto.toOttoMessageEntity(): OttoMessageEntity {
    return OttoMessageEntity(
        id = id,
        role = role,
        text = text,
        taskId = taskId,
        source = source,
        createdAt = at,
        delivery = OttoDelivery.Delivered,
        actionId = actionId,
        aboutTaskId = aboutTaskId,
        fileId = file?.fileId,
        fileName = file?.name,
        fileMime = file?.mime,
        fileSize = file?.size,
        fileTitle = file?.title,
        filePath = file?.path,
        profile = profile.toStoredProfile(),
        say = say?.toStoredSay(),
    ).withReplyTo(replyTo)
}

internal fun OttoMessageEntity.toOttoMessage(): OttoMessage {
    return OttoMessage(
        id = id,
        role = when (role) {
            ChatRole.Assistant -> OttoRole.Assistant
            ChatRole.Owner -> OttoRole.Owner
            ChatRole.Event -> OttoRole.Event
        },
        text = text,
        taskId = taskId,
        source = source,
        createdAt = createdAt,
        delivery = delivery,
        actionId = actionId,
        aboutTaskId = aboutTaskId,
        file = toOttoFile(),
        replyTo = toOttoReply(),
        profile = profile.toOttoProfile(),
        say = say?.toOttoSay(),
        macId = macId,
    )
}

/** The file the message hands the owner; `null` when it hands none. */
internal fun OttoMessageEntity.toOttoHandedFile(): OttoHandedFile? {
    val file = toOttoFile() ?: return null
    return OttoHandedFile(
        messageId = id,
        fileId = file.fileId,
        name = file.name,
        mime = file.mime,
        size = file.size,
        title = file.title,
        path = file.path,
        createdAt = createdAt,
    )
}

/** The file the message hands the owner; `null` unless the columns hold one whole. */
private fun OttoMessageEntity.toOttoFile(): OttoFile? {
    if (fileId == null || fileName == null || fileSize == null) {
        return null
    }
    return OttoFile(
        fileId = fileId,
        name = fileName,
        mime = fileMime ?: OCTET_STREAM,
        size = fileSize,
        title = fileTitle,
        path = filePath,
    )
}

private const val OCTET_STREAM = "application/octet-stream"

internal fun OttoMessageEntity.withReplyTo(reply: ReplyToDto?): OttoMessageEntity {
    return copy(
        replyToId = reply?.messageId,
        replyToText = reply?.text,
        replyToAuthor = reply?.author,
        replyToTaskId = reply?.taskId,
    )
}

/** An entity keeps the reply flat; the author is the wire's word, one this version does not know is [OttoReplyAuthor.Other]. */
internal fun OttoMessageEntity.toOttoReply(): OttoReply? {
    val id = replyToId ?: return null
    return OttoReply(
        messageId = id,
        text = replyToText.orEmpty(),
        author = when (replyToAuthor) {
            "owner" -> OttoReplyAuthor.Owner
            "otto" -> OttoReplyAuthor.Otto
            "worker" -> OttoReplyAuthor.Worker
            "event" -> OttoReplyAuthor.Event
            else -> OttoReplyAuthor.Other
        },
        taskId = replyToTaskId,
    )
}

internal fun OttoReplyAuthor.toWire(): String {
    return when (this) {
        OttoReplyAuthor.Owner -> "owner"
        OttoReplyAuthor.Otto -> "otto"
        OttoReplyAuthor.Worker -> "worker"
        OttoReplyAuthor.Event -> "event"
        OttoReplyAuthor.Other -> "other"
    }
}
