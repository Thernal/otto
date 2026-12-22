package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.ChatEntryDto
import io.thernal.otto.core.protocol.ChatRole
import io.thernal.otto.core.protocol.InboxKind
import io.thernal.otto.core.protocol.InboxMessageDto
import io.thernal.otto.core.protocol.ReplyToDto
import io.thernal.otto.features.otto.impl.domain.model.OttoReply
import io.thernal.otto.features.otto.impl.domain.model.OttoReplyAuthor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OttoMessageReplyMapperTest {
    private val replyTo = ReplyToDto(
        messageId = "100-0000",
        text = "The sign-out button",
        author = "otto",
        taskId = "t1",
    )

    @Test
    fun `an inbox message keeps the reply through the entity to the domain`() {
        val message = inbox(replyTo = replyTo).toOttoMessageEntity(key = "-k").toOttoMessage()

        assertEquals(
            OttoReply(
                messageId = "100-0000",
                text = "The sign-out button",
                author = OttoReplyAuthor.Otto,
                taskId = "t1",
            ),
            message.replyTo,
        )
    }

    @Test
    fun `a history entry keeps the reply and one without has none`() {
        val answered = ChatEntryDto(id = "2", role = ChatRole.Owner, text = "Bunu da", replyTo = replyTo, at = 2)
            .toOttoMessageEntity()
        val plain = ChatEntryDto(id = "3", role = ChatRole.Owner, text = "Salam", at = 3).toOttoMessageEntity()

        assertEquals("100-0000", answered.replyToId)
        assertEquals("otto", answered.replyToAuthor)
        assertEquals("t1", answered.replyToTaskId)
        assertEquals(OttoReplyAuthor.Otto, answered.toOttoMessage().replyTo?.author)
        assertNull(plain.replyToId)
        assertNull(plain.toOttoMessage().replyTo)
    }

    @Test
    fun `a message from before replies has none`() {
        val message = inbox(replyTo = null).toOttoMessageEntity(key = "-k")

        assertNull(message.replyToId)
        assertNull(message.replyToText)
        assertNull(message.replyToAuthor)
        assertNull(message.replyToTaskId)
        assertNull(message.toOttoMessage().replyTo)
    }

    @Test
    fun `each author is read and an unknown one is another`() {
        val authors = listOf("owner", "otto", "worker", "event", "robot").map { author ->
            inbox(replyTo = replyTo.copy(author = author, taskId = null)).toOttoMessageEntity(key = "-k")
                .toOttoMessage().replyTo
        }

        assertEquals(
            listOf(
                OttoReplyAuthor.Owner,
                OttoReplyAuthor.Otto,
                OttoReplyAuthor.Worker,
                OttoReplyAuthor.Event,
                OttoReplyAuthor.Other,
            ),
            authors.map { reply -> reply?.author },
        )
        assertNull(authors.first()?.taskId)
    }

    private fun inbox(replyTo: ReplyToDto?): InboxMessageDto {
        return InboxMessageDto(
            kind = InboxKind.Otto,
            macId = "m",
            mac = "Mac",
            sessionId = "s",
            accountId = "",
            alias = "personal",
            project = "Otto",
            title = "You",
            text = "Bunu da",
            messageId = "200-0000",
            role = ChatRole.Owner,
            replyTo = replyTo,
            createdAt = 200,
        )
    }
}
