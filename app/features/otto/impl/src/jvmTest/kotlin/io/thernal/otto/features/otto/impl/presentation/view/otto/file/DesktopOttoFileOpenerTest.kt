package io.thernal.otto.features.otto.impl.presentation.view.otto.file

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopOttoFileOpenerTest {
    @Test
    fun `a file that is only looked at is opened`() {
        listOf("spec.md", "Plan.PDF", "photo.jpeg", "notes.v2.txt").forEach { name ->
            assertTrue(isViewable(fileName = name), name)
        }
    }

    @Test
    fun `a file that could run is never opened`() {
        listOf(
            "run.command", "run.sh", "Otto.app", "setup.pkg", "setup.exe", "run.bat", "link.webloc", "page.html",
            "archive.zip", "photo.png.command", "README", "",
        ).forEach { name ->
            assertFalse(isViewable(fileName = name), name)
        }
    }
}
