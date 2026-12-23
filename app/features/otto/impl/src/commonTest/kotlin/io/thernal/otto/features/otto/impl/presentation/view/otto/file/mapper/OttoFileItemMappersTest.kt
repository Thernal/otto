package io.thernal.otto.features.otto.impl.presentation.view.otto.file.mapper

import io.thernal.otto.features.otto.api.domain.model.OttoHandedFile
import io.thernal.otto.features.otto.impl.presentation.view.otto.file.model.OttoFileKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OttoFileItemMappersTest {
    @Test
    fun `a size is in bytes and KB or MB with a decimal only when there is one`() {
        assertEquals(expected = "0 B", actual = 0L.toOttoFileSize())
        assertEquals(expected = "812 B", actual = 812L.toOttoFileSize())
        assertEquals(expected = "1 KB", actual = 1_024L.toOttoFileSize())
        assertEquals(expected = "1.5 KB", actual = 1_536L.toOttoFileSize())
        assertEquals(expected = "12.4 KB", actual = 12_700L.toOttoFileSize())
        assertEquals(expected = "1 MB", actual = 1_048_576L.toOttoFileSize())
        assertEquals(expected = "19.5 MB", actual = 20_450_000L.toOttoFileSize())
    }

    @Test
    fun `markdown and plain text open in the app and by type or by extension`() {
        assertEquals(OttoFileKind.Markdown, toOttoFileKind(name = "plan.md", mime = "text/markdown"))
        assertEquals(OttoFileKind.Markdown, toOttoFileKind(name = "plan.MARKDOWN", mime = "application/octet-stream"))
        assertEquals(OttoFileKind.Text, toOttoFileKind(name = "run.log", mime = "text/plain; charset=utf-8"))
        assertEquals(OttoFileKind.Text, toOttoFileKind(name = "data.json", mime = "application/json"))
        assertEquals(OttoFileKind.Text, toOttoFileKind(name = "notes.txt", mime = "application/octet-stream"))
        assertTrue(OttoFileKind.Markdown.isViewable && OttoFileKind.Text.isViewable)
    }

    @Test
    fun `any other type goes to another app`() {
        assertEquals(OttoFileKind.Pdf, toOttoFileKind(name = "report.pdf", mime = "application/pdf"))
        assertEquals(OttoFileKind.Image, toOttoFileKind(name = "shot.png", mime = "image/png"))
        assertEquals(OttoFileKind.Other, toOttoFileKind(name = "build.apk", mime = "application/octet-stream"))
        assertFalse(OttoFileKind.Other.isViewable || OttoFileKind.Pdf.isViewable || OttoFileKind.Image.isViewable)
    }

    @Test
    fun `the card's item has its size and kind as the card shows them and no empty title`() {
        val item = OttoHandedFile(
            messageId = "m1",
            fileId = "f1",
            name = "plan.md",
            mime = "text/markdown",
            size = 2_048,
            title = " ",
            path = "~/.cache/plan.md",
            createdAt = 1,
        ).toOttoFileItem()

        assertEquals(expected = "2 KB", actual = item.size)
        assertEquals(expected = OttoFileKind.Markdown, actual = item.kind)
        assertNull(item.title)
        assertEquals(expected = "~/.cache/plan.md", actual = item.path)
    }
}
