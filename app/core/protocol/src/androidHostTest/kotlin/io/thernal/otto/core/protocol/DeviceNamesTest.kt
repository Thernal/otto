package io.thernal.otto.core.protocol

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceNamesTest {
    @Test
    fun listsAreTheProtocolsSizeWithNoWordTwiceOrInBoth() {
        assertEquals(65, DeviceNames.ADJECTIVES.size)
        assertEquals(65, DeviceNames.NOUNS.size)
        assertEquals(130, (DeviceNames.ADJECTIVES + DeviceNames.NOUNS).toSet().size)
    }

    @Test
    fun aDefaultNameIsAnAdjectiveAndANoun() {
        val (adjective, noun) = DeviceNames.default(taken = emptyList(), random = Random(1)).split(" ")

        assertTrue(adjective in DeviceNames.ADJECTIVES)
        assertTrue(noun in DeviceNames.NOUNS)
    }

    @Test
    fun aClashDrawsAgainWithoutCase() {
        val first = DeviceNames.default(taken = emptyList(), random = Random(7))

        val second = DeviceNames.default(taken = listOf(first.uppercase()), random = Random(7))

        assertNotEquals(first, second)
    }

    @Test
    fun aNameIsTrimmedAndBoundedAndHasNoControlCharacters() {
        assertEquals("Workshop", DeviceNames.valid("  Workshop "))
        assertEquals(40, DeviceNames.valid("a".repeat(40))?.length)
        assertNull(DeviceNames.valid("a".repeat(41)))
        assertNull(DeviceNames.valid("   "))
        assertNull(DeviceNames.valid("two\nlines"))
    }
}
