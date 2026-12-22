package io.thernal.otto.features.otto.impl.data.mapper

import io.thernal.otto.core.protocol.ChatEntryDto
import io.thernal.otto.core.protocol.ChatFileDto
import io.thernal.otto.core.protocol.ChatRole
import io.thernal.otto.core.protocol.InboxKind
import io.thernal.otto.core.protocol.InboxMessageDto
import io.thernal.otto.features.otto.impl.domain.model.OttoFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OttoMessageEntityMapperTest {
    private val file = ChatFileDto(
        fileId = "file-1",
        name = "spec.md",
        mime = "text/markdown",
        size = 2_048,
        title = "The spec",
        path = "~/.cache/otto-work/outgoing/spec.md",
    )

    @Test
    fun `an inbox message keeps its file through the entity to the message`() {
        val message = inbox(file = file).toOttoMessageEntity(key = "key").toOttoMessage()

        assertEquals(
            expected = OttoFile(
                fileId = "file-1",
                name = "spec.md",
                mime = "text/markdown",
                size = 2_048,
                title = "The spec",
                path = "~/.cache/otto-work/outgoing/spec.md",
            ),
            actual = message.file,
        )
        assertEquals(expected = "task-1", actual = message.taskId)
    }

    @Test
    fun `a history entry keeps its file`() {
        val entry = ChatEntryDto(id = "m1", role = ChatRole.Assistant, text = "📎 spec.md", file = file, at = 1)

        assertEquals(expected = "file-1", actual = entry.toOttoMessageEntity().toOttoMessage().file?.fileId)
    }

    @Test
    fun `a file with no title or path keeps neither`() {
        val bare = file.copy(title = null, path = null)

        val kept = inbox(file = bare).toOttoMessageEntity(key = "key").toOttoMessage().file

        assertNull(kept?.title)
        assertNull(kept?.path)
    }

    @Test
    fun `a message without a file has none`() {
        assertNull(inbox(file = null).toOttoMessageEntity(key = "key").toOttoMessage().file)
    }

    private fun inbox(file: ChatFileDto?): InboxMessageDto {
        return InboxMessageDto(
            kind = InboxKind.Otto,
            macId = "mac",
            mac = "Mac",
            sessionId = "",
            accountId = "",
            alias = "",
            project = "",
            title = "Otto",
            text = "📎 spec.md (2 KB)",
            messageId = "m1",
            role = ChatRole.Assistant,
            taskId = "task-1",
            aboutTaskId = "task-1",
            file = file,
            createdAt = 1,
        )
    }
}
