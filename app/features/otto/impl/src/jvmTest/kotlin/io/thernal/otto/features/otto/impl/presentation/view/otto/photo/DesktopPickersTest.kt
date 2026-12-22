package io.thernal.otto.features.otto.impl.presentation.view.otto.photo

import io.thernal.otto.core.platform.api.data.PlatformContext
import io.thernal.otto.features.otto.impl.data.source.ottoUriReader
import okio.buffer
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DesktopPickersTest {
    private val folder: File = Files.createTempDirectory("otto-pickers").toFile()

    @AfterTest
    fun deleteFolder() {
        folder.deleteRecursively()
    }

    @Test
    fun `a picked file is read back from its address`() {
        val file = folder.resolve("my notes ü.txt").apply { writeText("hello") }

        val picked = described(file = file)

        assertEquals(expected = "my notes ü.txt", actual = picked.name)
        assertEquals(expected = 5L, actual = picked.size)
        val reader = ottoUriReader(platformContext = PlatformContext(filesDirectory = folder.toPath()))
        assertEquals(expected = "hello", actual = reader.open(picked.uri).buffer().use { source -> source.readUtf8() })
    }

    @Test
    fun `a large photo is scaled down to a JPEG`() {
        val photo = assertNotNull(photoOf(file = png(width = 4000, height = 1000)))

        assertEquals(expected = "photo.jpg", actual = photo.name)
        assertEquals(expected = "image/jpeg", actual = photo.mime)
        val image = ImageIO.read(ByteArrayInputStream(photo.bytes))
        assertEquals(expected = OTTO_PHOTO_MAX_SIDE to 480, actual = image.width to image.height)
    }

    @Test
    fun `a small photo keeps its size and its clear parts turn white`() {
        val photo = assertNotNull(photoOf(file = png(width = 40, height = 30)))

        val image = ImageIO.read(ByteArrayInputStream(photo.bytes))
        assertEquals(expected = 40 to 30, actual = image.width to image.height)
        assertEquals(expected = 0xFFFFFF, actual = image.getRGB(20, 15) and 0xFFFFFF)
    }

    @Test
    fun `a file that is no picture gives no photo`() {
        assertNull(photoOf(file = folder.resolve("fake.png").apply { writeText("not a picture") }))
    }

    /** A picture with nothing drawn on it: all of it is clear. */
    private fun png(
        width: Int,
        height: Int,
    ): File {
        val file = folder.resolve("photo.png")
        ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB), "png", file)
        return file
    }
}
