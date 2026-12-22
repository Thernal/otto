package io.thernal.otto.desktop.platform

import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.desktop.crashLogFile
import io.thernal.otto.desktop.desk.revealCommand
import io.thernal.otto.desktop.desk.revealWords
import io.thernal.otto.desktop.trayImage
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SystemWordsTest {
    @Test
    fun `a file is shown in Finder on a Mac and in its folder elsewhere`() {
        val file = File("/tmp/a b/report.md")
        assertEquals("Show in Finder", revealWords(HostOs.MacOs))
        assertEquals("Show in folder", revealWords(HostOs.Linux))
        assertEquals("Show in folder", revealWords(HostOs.Windows))
        assertEquals(listOf("open", "-R", file.path), revealCommand(file, HostOs.MacOs))
        assertEquals(listOf("explorer.exe", "/select,", file.path), revealCommand(file, HostOs.Windows))
        assertEquals(listOf("xdg-open", file.absoluteFile.parent), revealCommand(file, HostOs.Linux))
    }

    @Test
    fun `the crash log goes where the system keeps logs`() {
        val none: (String) -> String? = { null }
        assertEquals(File("/h/Library/Logs/Otto/desktop.log"), crashLogFile(HostOs.MacOs, "/h", none))
        assertEquals(File("/h/.local/state/otto/desktop.log"), crashLogFile(HostOs.Linux, "/h", none))
        assertEquals(File("/h/AppData/Local/Otto/Logs/desktop.log"), crashLogFile(HostOs.Windows, "/h", none))
    }

    @Test
    fun `the tray's icon is light off a Mac, where a tray may be dark`() {
        val middleOfDisc = 12
        val mac = trayImage(0, HostOs.MacOs).getRGB(middleOfDisc, 32)
        assertNotEquals(mac, trayImage(0, HostOs.Linux).getRGB(middleOfDisc, 32))
    }
}
