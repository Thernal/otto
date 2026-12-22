package io.thernal.otto.features.asks.impl.presentation.notification.mapper

import io.thernal.otto.core.protocol.PushDto
import io.thernal.otto.core.protocol.PushKind
import io.thernal.otto.features.asks.api.domain.model.Ask
import io.thernal.otto.features.asks.api.domain.model.AskKind
import io.thernal.otto.features.asks.api.domain.model.AskOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import io.thernal.otto.core.protocol.AskKind as AskKindDto

class PushAskMapperTest {
    private val ask = Ask(
        id = "a1",
        kind = AskKind.Choice,
        macId = "m",
        mac = "Mac",
        sessionId = "s",
        accountId = "acc",
        alias = "personal",
        project = "otto",
        taskId = null,
        title = "otto",
        text = "Which one?",
        options = listOf(AskOption(id = "prod", label = "Production")),
        questions = emptyList(),
        createdAt = 1,
        expiresAt = 2,
    )

    @Test
    fun `a choice pushed without its options gets them and its text from the ask`() {
        val push = PushDto(kind = PushKind.Ask, id = "a1", askKind = AskKindDto.Choice)

        assertTrue(push.isCut())
        val full = push.completedBy(ask)

        assertEquals("Which one?", full.body)
        assertEquals("""[{"id":"prod","label":"Production"}]""", full.options)
        assertFalse(full.isCut())
    }

    @Test
    fun `a permission pushed whole is not cut`() {
        val push = PushDto(kind = PushKind.Ask, id = "a1", askKind = AskKindDto.Permission, body = "Run make?")

        assertFalse(push.isCut())
    }

    @Test
    fun `a choice cut to its status gets the ask's words as its detail`() {
        val push = PushDto(
            kind = PushKind.Ask,
            id = "a1",
            askKind = AskKindDto.Choice,
            title = "otto",
            body = "Needs you",
        )

        val full = push.completedBy(ask)

        assertEquals("Needs you", full.body)
        assertEquals("Which one?", full.detail)
    }

    @Test
    fun `opened out a notification shows its status and then what it is about`() {
        val status = PushDto(kind = PushKind.Ask, id = "a1", title = "Otto/mac", body = "Asks permission")

        assertEquals("Asks permission", status.openedOut())
        assertEquals("Asks permission\nmake release", status.copy(detail = "make release").openedOut())
        assertEquals(null, PushDto(kind = PushKind.Inbox, id = "p1").openedOut())
    }
}
