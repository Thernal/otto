package io.thernal.otto.core.protocol

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatAttachmentTest {
    @Test
    fun `the message names each file in a paragraph of its own after the text`() {
        val text = ChatAttachment.join(text = "  Look at this  ", attachments = listOf(IMAGE, LOG))

        assertEquals(
            "Look at this\n\n[attached file shot.png: $DIR/shot.png]\n\n[attached file build log.txt: $DIR/build log.txt]",
            text,
        )
    }

    @Test
    fun `split gives back the text and the files`() {
        val (text, attachments) = ChatAttachment.split(
            text = ChatAttachment.join(text = "Look at this", attachments = listOf(IMAGE, LOG)),
        )

        assertEquals("Look at this", text)
        assertEquals(listOf(IMAGE, LOG), attachments)
        assertTrue(attachments[0].isImage)
        assertFalse(attachments[1].isImage)
    }

    @Test
    fun `a file on another Mac is read too and a plain bracket stays text`() {
        val (text, attachments) = ChatAttachment.split(
            text = "[attached file shot.png: $DIR/shot.png, on the Mac work]",
        )

        assertEquals("", text)
        assertEquals(listOf(IMAGE), attachments)
        assertEquals("[attached file later]" to emptyList(), ChatAttachment.split(text = "[attached file later]"))
    }

    private companion object {
        const val DIR = "/Users/owner/.cache/otto-work/attachments/2026-11-21"
        val IMAGE = ChatAttachment(name = "shot.png", path = "$DIR/shot.png")
        val LOG = ChatAttachment(name = "build log.txt", path = "$DIR/build log.txt")
    }
}
