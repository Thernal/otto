package io.thernal.otto.features.otto.impl.presentation.view.otto.mapper

import io.thernal.otto.features.otto.impl.domain.model.OttoDelivery
import io.thernal.otto.features.otto.impl.domain.model.OttoFile
import io.thernal.otto.features.otto.impl.domain.model.OttoMessage
import io.thernal.otto.features.otto.impl.domain.model.OttoRole
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageItem
import io.thernal.otto.features.otto.impl.presentation.view.otto.model.OttoMessageKind
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OttoItemMappersTest {
    @Test
    fun `Otto's name heads each run of its messages`() {
        val shown = listOf(
            message(id = "1", kind = OttoMessageKind.Otto, text = "a"),
            message(id = "2", kind = OttoMessageKind.Otto, text = "b"),
            message(id = "3", kind = OttoMessageKind.Owner, text = "c"),
            message(id = "4", kind = OttoMessageKind.Otto, text = "d"),
            message(id = "5", kind = OttoMessageKind.Event, text = "e"),
            message(id = "6", kind = OttoMessageKind.Otto, text = "f"),
        ).named()

        assertEquals(listOf(true, false, true, true, true, true), shown.map { item -> item.isNamed })
    }

    @Test
    fun `a question that asks no what or which is answered by yes or no`() {
        assertTrue("Tests pass. Shall I push the branch?".isYesNoQuestion())
        assertTrue("Merge it now?".isYesNoQuestion())
        assertTrue("Testlər keçdi. Push edim?".isYesNoQuestion())
        assertTrue("**Ready to release?**".isYesNoQuestion())
    }

    @Test
    fun `an open question or a choice of two or a statement is not`() {
        assertFalse("Which test account should the worker use?".isYesNoQuestion())
        assertFalse("Should I merge or wait for the review?".isYesNoQuestion())
        assertFalse("Hansı hesabla daxil olsun?".isYesNoQuestion())
        assertFalse("İndi edim, yoxsa sabah?".isYesNoQuestion())
        assertFalse("Shall I push? Here is the diff:".isYesNoQuestion())
        assertFalse("Done.".isYesNoQuestion())
        assertFalse("?".isYesNoQuestion())
    }

    @Test
    fun `only the last sentence counts`() {
        assertTrue("What changed: the tag. Shall I go on?".isYesNoQuestion())
        assertFalse("It is done. Why did it fail?".isYesNoQuestion())
    }

    @Test
    fun `only Otto's newest message is offered the answers`() {
        val question = message(id = "2", kind = OttoMessageKind.Otto, text = "Shall I push?")
        val earlier = message(id = "1", kind = OttoMessageKind.Otto, text = "Shall I test?")

        val shown = listOf(earlier, question).withReplies()

        assertEquals(listOf(false, true), shown.map { item -> item.isYesNo })
    }

    @Test
    fun `a question answered already or an event's is offered nothing`() {
        val question = message(id = "1", kind = OttoMessageKind.Otto, text = "Shall I push?")
        val answer = message(id = "2", kind = OttoMessageKind.Owner, text = "Yes")
        val event = message(id = "3", kind = OttoMessageKind.Event, text = "Worker asks: continue?")

        assertTrue(listOf(question, answer).withReplies().none { item -> item.isYesNo })
        assertTrue(listOf(event).withReplies().none { item -> item.isYesNo })
    }

    @Test
    fun `a message with a file is an item with the file's card and its fallback text`() {
        val item = OttoMessage(
            id = "m1",
            role = OttoRole.Assistant,
            text = "📎 plan.md (2 KB)",
            taskId = null,
            source = null,
            createdAt = 0,
            delivery = OttoDelivery.Delivered,
            actionId = null,
            file = OttoFile(
                fileId = "f1",
                name = "plan.md",
                mime = "text/markdown",
                size = 2_048,
                title = "The plan",
                path = null,
            ),
        ).toOttoMessageItem(timeZone = TimeZone.UTC, today = 0)

        assertEquals(expected = OttoMessageKind.Otto, actual = item.kind)
        assertEquals(expected = "📎 plan.md (2 KB)", actual = item.text)
        assertEquals(expected = "f1", actual = item.file?.fileId)
        assertEquals(expected = "The plan", actual = item.file?.title)
    }

    private fun message(
        id: String,
        kind: OttoMessageKind,
        text: String,
    ): OttoMessageItem {
        return OttoMessageItem(id = id, kind = kind, text = text, time = "12:00", source = null, delivery = null)
    }
}
