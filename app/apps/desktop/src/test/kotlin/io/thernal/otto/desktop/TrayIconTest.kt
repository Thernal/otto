package io.thernal.otto.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class TrayIconTest {
    private fun pixels(image: java.awt.image.BufferedImage) = image.getRGB(0, 0, image.width, image.height, null, 0, image.width).toList()

    @Test
    fun `the icon carries the count, with another picture for each and an amber disc once something waits`() {
        val none = trayImage(0)
        val three = trayImage(3)
        val many = trayImage(120)
        assertEquals(64, none.width)
        assertNotEquals(none.getRGB(8, 32), three.getRGB(8, 32))
        assertNotEquals(pixels(three), pixels(many))
        assertNotEquals(pixels(none), pixels(three))
    }
}
