package io.thernal.otto.features.asks.impl.presentation.notification.mapper

import io.thernal.otto.core.protocol.AskOptionDto
import io.thernal.otto.core.protocol.ProtocolJson
import io.thernal.otto.core.protocol.PushDto
import io.thernal.otto.features.asks.impl.presentation.notification.model.NoticeActions
import io.thernal.otto.features.asks.impl.presentation.notification.model.NoticeChannel
import io.thernal.otto.features.asks.impl.presentation.notification.model.PushNotice
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A test per kind of push, each on the daemon's own fixture of it (`tests/fixtures/push/`). */
class PushNoticeMapperTest {
    @Test
    fun `a permission lands at its ask with No and Yes`() {
        val notice = notice(
            """"kind":"ask","askKind":"permission","route":"$AGENT?at=ask:-Of1"""",
        )

        assertEquals(needsYou(link = "$AGENT?at=ask:-Of1", actions = NoticeActions.Permission), notice)
    }

    @Test
    fun `a question has its options and a field for other words`() {
        val notice = notice(
            """"kind":"ask","askKind":"question","options":"$TWO_OPTIONS","route":"$AGENT?at=ask:-Of1"""",
        )

        val actions = NoticeActions.Question(options = listOf(option("a"), option("b")), hasOwnAnswer = true)
        assertEquals(needsYou(link = "$AGENT?at=ask:-Of1", actions = actions), notice)
    }

    @Test
    fun `a question with more options than keys is answered in the app`() {
        val notice = notice(""""kind":"ask","askKind":"question","options":"$FOUR_OPTIONS"""")

        val actions = NoticeActions.Question(options = emptyList(), hasOwnAnswer = false)
        assertEquals(needsYou(link = null, actions = actions), notice)
    }

    @Test
    fun `a wait for a reply has a reply field`() {
        val notice = notice(""""kind":"ask","askKind":"text","route":"$AGENT?at=ask:-Of1"""")

        assertEquals(needsYou(link = "$AGENT?at=ask:-Of1", actions = NoticeActions.Reply), notice)
    }

    @Test
    fun `a done agent is quiet and lands at the result`() {
        val notice = notice(""""kind":"ask","askKind":"text","route":"$AGENT?at=result","quiet":"true"""")

        assertEquals(
            PushNotice(channel = NoticeChannel.Quiet, link = "$AGENT?at=result", actions = NoticeActions.Reply),
            notice,
        )
    }

    @Test
    fun `a failed turn's retry has its options and lands at the failure`() {
        val notice = notice(
            """"kind":"ask","askKind":"choice","options":"$FOUR_OPTIONS","route":"$AGENT?at=failure"""",
        )

        val actions = NoticeActions.Choices(options = listOf(option("a"), option("b"), option("c")))
        assertEquals(needsYou(link = "$AGENT?at=failure", actions = actions), notice)
    }

    @Test
    fun `a failed agent has Open and Start again`() {
        val notice = notice(""""kind":"inbox","inboxKind":"failure",$IDS,"route":"$AGENT?at=failure"""")

        val actions = NoticeActions.OpenOrStartAgain(macId = "mac", sessionId = "session")
        assertEquals(needsYou(link = "$AGENT?at=failure", actions = actions), notice)
    }

    @Test
    fun `a stuck agent has Open and lands at its screen`() {
        val notice = notice(""""kind":"inbox","inboxKind":"notification",$IDS,"route":"$AGENT?at=screen"""")

        assertEquals(needsYou(link = "$AGENT?at=screen", actions = NoticeActions.Open), notice)
    }

    @Test
    fun `a working agent's note has Open on the agents' channel`() {
        val notice = notice(""""kind":"inbox","inboxKind":"notification",$IDS,"route":"$AGENT"""")

        assertEquals(PushNotice(NoticeChannel.Agents, link = AGENT, actions = NoticeActions.Open), notice)
    }

    @Test
    fun `a done agent's note is quiet`() {
        val notice = notice(
            """"kind":"inbox","inboxKind":"notification",$IDS,"route":"$AGENT?at=result","quiet":"true"""",
        )

        assertEquals(
            PushNotice(NoticeChannel.Quiet, link = "$AGENT?at=result", actions = NoticeActions.Open),
            notice,
        )
    }

    @Test
    fun `Otto ready is quiet opens the agent and has no key`() {
        val notice = notice(""""kind":"inbox","inboxKind":"otto","route":"$AGENT","quiet":"true"""")

        assertEquals(PushNotice(NoticeChannel.Quiet, link = AGENT, actions = NoticeActions.None), notice)
    }

    @Test
    fun `Otto's message lands at it`() {
        val notice = notice(""""kind":"inbox","inboxKind":"otto","route":"otto://otto?at=17-2"""")

        assertEquals(otto(link = "otto://otto?at=17-2"), notice)
    }

    @Test
    fun `Otto's failure opens its chat with no key`() {
        val notice = notice(""""kind":"inbox","inboxKind":"failure",$IDS,"route":"otto://otto"""")

        assertEquals(otto(link = "otto://otto"), notice)
    }

    @Test
    fun `an action card opens Otto's chat with no key`() {
        val notice = notice(""""kind":"action","taskId":"-OfT1","route":"otto://otto"""")

        assertEquals(otto(link = "otto://otto"), notice)
    }

    @Test
    fun `a push without a route opens as before`() {
        assertEquals(otto(link = "otto://task?id=-OfT1"), notice(""""kind":"action","taskId":"-OfT1""""))
        assertEquals(
            otto(link = "otto://chat?profile=work"),
            notice(""""kind":"inbox","inboxKind":"otto","profile":"work""""),
        )
        assertEquals(
            needsYou(link = null, actions = NoticeActions.Permission),
            notice(""""kind":"ask","askKind":"permission""""),
        )
    }

    @Test
    fun `an ask without a route opens the chat of the agent that asks at the ask`() {
        assertEquals(
            needsYou(link = "$AGENT?at=ask:-Of1", actions = NoticeActions.Permission),
            notice(""""kind":"ask","askKind":"permission","taskId":"-OfT1",$IDS"""),
        )
    }

    @Test
    fun `a link of another scheme is not followed`() {
        val notice = notice(""""kind":"ask","askKind":"text","route":"https://example.com"""")

        assertEquals(needsYou(link = null, actions = NoticeActions.Reply), notice)
    }

    @Test
    fun `a session's message without a route is not this feature's`() {
        assertNull(notice(""""kind":"inbox","inboxKind":"notification",$IDS"""))
    }

    @Test
    fun `a closed ask and a result show nothing`() {
        assertNull(notice(""""kind":"askClosed""""))
        assertNull(notice(""""kind":"result""""))
    }

    private fun notice(fields: String): PushNotice? {
        val push = ProtocolJson.decodeFromString(
            deserializer = PushDto.serializer(),
            string = """{"id":"-Of1",$fields}""",
        )
        return push.toPushNotice()
    }

    private fun needsYou(
        link: String?,
        actions: NoticeActions,
    ): PushNotice {
        return PushNotice(channel = NoticeChannel.NeedsYou, link = link, actions = actions)
    }

    private fun otto(link: String): PushNotice {
        return PushNotice(channel = NoticeChannel.Otto, link = link, actions = NoticeActions.None)
    }

    private fun option(id: String): AskOptionDto {
        return AskOptionDto(id = id, label = id)
    }

    private companion object {
        const val AGENT = "otto://agent/mac/session"
        const val IDS = """"macId":"mac","sessionId":"session""""
        const val TWO_OPTIONS = """[{\"id\":\"a\",\"label\":\"a\"},{\"id\":\"b\",\"label\":\"b\"}]"""
        const val FOUR_OPTIONS =
            """[{\"id\":\"a\",\"label\":\"a\"},{\"id\":\"b\",\"label\":\"b\"},""" +
                """{\"id\":\"c\",\"label\":\"c\"},{\"id\":\"d\",\"label\":\"d\"}]"""
    }
}
