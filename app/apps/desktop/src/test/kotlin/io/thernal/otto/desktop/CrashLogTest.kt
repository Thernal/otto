package io.thernal.otto.desktop

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertTrue

class CrashLogTest {
    @Test
    fun `a crash is appended with where it happened and its whole stack trace`() {
        val file = File(createTempDirectory("otto-crash").toFile(), "Logs/Otto/desktop.log")
        val log = CrashLog(file)

        log.write(IllegalArgumentException("layouts are not part of the same hierarchy"), where = "window Otto")
        log.write(IllegalStateException("second"), where = "thread main")

        val text = file.readText()
        assertTrue("window Otto\njava.lang.IllegalArgumentException: layouts are not part of the same hierarchy" in text, text)
        assertTrue("\tat io.thernal.otto.desktop.CrashLogTest" in text, text)
        assertTrue("thread main\njava.lang.IllegalStateException: second" in text, text)
    }
}
