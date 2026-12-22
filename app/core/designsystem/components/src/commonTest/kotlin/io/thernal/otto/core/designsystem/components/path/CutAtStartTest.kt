package io.thernal.otto.core.designsystem.components.path

import kotlin.test.Test
import kotlin.test.assertEquals

class CutAtStartTest {
    @Test
    fun `a path that fits is whole`() {
        assertEquals("~/a/b", cutAtStart("~/a/b") { it.length <= 5 })
    }

    @Test
    fun `a long path keeps its longest end`() {
        assertEquals("…app/Compose", cutAtStart("~/Desktop/app/Compose") { it.length <= 12 })
    }

    @Test
    fun `no room leaves the ellipsis`() {
        assertEquals("…", cutAtStart("~/Desktop") { false })
    }
}
