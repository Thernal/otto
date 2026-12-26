package io.thernal.otto.features.asks.impl.presentation.notification.mapper

import io.thernal.otto.core.protocol.InboxKind
import io.thernal.otto.core.protocol.PushDto
import io.thernal.otto.core.protocol.PushKind
import kotlin.test.Test
import kotlin.test.assertEquals

class PushChatMapperTest {
    @Test
    fun `an agent's ask, note and finish share its chat`() {
        val ask = push(kind = PushKind.Ask, id = "-ask1", sessionId = "s1")
        val note = push(kind = PushKind.Inbox, id = "-m1", sessionId = "s1", inboxKind = InboxKind.Notification)
        val done = push(kind = PushKind.Inbox, id = "-m2", route = "otto://agent/m1/s1?at=end")

        assertEquals(listOf("agent:s1", "agent:s1", "agent:s1"), listOf(ask, note, done).map(PushDto::chatKey))
    }

    @Test
    fun `two agents are two chats`() {
        val one = push(kind = PushKind.Inbox, id = "-m1", sessionId = "s1")
        val other = push(kind = PushKind.Inbox, id = "-m2", sessionId = "s2")

        assertEquals("agent:s1", one.chatKey())
        assertEquals("agent:s2", other.chatKey())
    }

    @Test
    fun `Otto's messages are its task's or its profile's chat`() {
        val task = push(
            kind = PushKind.Inbox,
            id = "-m1",
            sessionId = "otto",
            inboxKind = InboxKind.Otto,
            taskId = "t1",
        )
        val main = push(kind = PushKind.Inbox, id = "-m2", sessionId = "otto", inboxKind = InboxKind.Otto)
        val work = push(kind = PushKind.Inbox, id = "-a1", inboxKind = InboxKind.Otto, profile = "work")
        val failure = push(kind = PushKind.Inbox, id = "-m3", route = "otto://otto")

        assertEquals("otto:t1", task.chatKey())
        assertEquals("otto:main:personal", main.chatKey())
        assertEquals("otto:main:work", work.chatKey())
        assertEquals("otto:main:personal", failure.chatKey())
    }

    @Test
    fun `a person's request is a notification of its own, not Otto's chat`() {
        val request = push(kind = PushKind.Inbox, id = "-m1", inboxKind = InboxKind.Otto, route = "otto://request/r1")

        assertEquals("otto://request/r1", request.chatKey())
    }

    @Test
    fun `a push that names no chat is its own`() {
        assertEquals("-r1", push(kind = PushKind.Inbox, id = "-r1").chatKey())
    }

    private fun push(
        kind: PushKind,
        id: String,
        sessionId: String? = null,
        inboxKind: InboxKind? = null,
        taskId: String? = null,
        profile: String? = null,
        route: String? = null,
    ): PushDto {
        return PushDto(
            kind = kind,
            id = id,
            sessionId = sessionId,
            inboxKind = inboxKind,
            taskId = taskId,
            profile = profile,
            route = route,
        )
    }
}
