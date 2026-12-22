package io.thernal.otto.features.otto.impl.domain.model

import io.thernal.otto.features.otto.api.domain.model.ottoFileSizeText
import kotlin.test.Test
import kotlin.test.assertEquals

class OttoFileLimitTest {
    @Test
    fun `a file of exactly 20 MB is accepted and one byte more is too large`() {
        assertEquals(20_971_520L, OTTO_FILE_MAX_BYTES)
        assertEquals(OttoFileVerdict.Accepted, ottoFileVerdict(size = OTTO_FILE_MAX_BYTES))
        assertEquals(OttoFileVerdict.TooLarge, ottoFileVerdict(size = OTTO_FILE_MAX_BYTES + 1))
    }

    @Test
    fun `a reported size of two gigabytes is too large without any file`() {
        assertEquals(OttoFileVerdict.TooLarge, ottoFileVerdict(size = 2L * 1_073_741_824L))
    }

    @Test
    fun `an empty file an unknown size and a negative one are unreadable`() {
        assertEquals(OttoFileVerdict.Accepted, ottoFileVerdict(size = 1))
        assertEquals(OttoFileVerdict.Unreadable, ottoFileVerdict(size = 0))
        assertEquals(OttoFileVerdict.Unreadable, ottoFileVerdict(size = null))
        assertEquals(OttoFileVerdict.Unreadable, ottoFileVerdict(size = -1))
    }

    @Test
    fun `a size reads as people read it`() {
        assertEquals("0 B", ottoFileSizeText(bytes = 0))
        assertEquals("812 B", ottoFileSizeText(bytes = 812))
        assertEquals("1.5 KB", ottoFileSizeText(bytes = 1536))
        assertEquals("2.0 MB", ottoFileSizeText(bytes = 2L * 1024 * 1024))
        assertEquals("20.0 MB", ottoFileSizeText(bytes = OTTO_FILE_MAX_BYTES))
    }
}
