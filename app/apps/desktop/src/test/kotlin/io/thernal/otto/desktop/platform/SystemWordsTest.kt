package io.thernal.otto.desktop.platform

import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.desktop.crashLogFile
import io.thernal.otto.desktop.trayImage
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SystemWordsTest {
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
