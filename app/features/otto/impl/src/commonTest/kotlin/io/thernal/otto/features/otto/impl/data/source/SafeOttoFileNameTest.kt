package io.thernal.otto.features.otto.impl.data.source

import kotlin.test.Test
import kotlin.test.assertEquals

class SafeOttoFileNameTest {
    @Test
    fun `a name keeps only its last segment`() {
        assertEquals(expected = "report.md", actual = safeOttoFileName("../../etc/report.md"))
        assertEquals(expected = "report.md", actual = safeOttoFileName("C:\\docs\\report.md"))
    }

    @Test
    fun `control characters and leading dots are dropped`() {
        assertEquals(expected = "env", actual = safeOttoFileName("..\u0000env"))
        assertEquals(expected = "a b.txt", actual = safeOttoFileName("a\n b.txt"))
    }

    @Test
    fun `a name with nothing left is a file`() {
        assertEquals(expected = "file", actual = safeOttoFileName("..."))
        assertEquals(expected = "file", actual = safeOttoFileName("dir/"))
    }
}
