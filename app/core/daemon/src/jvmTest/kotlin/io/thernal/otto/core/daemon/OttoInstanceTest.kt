package io.thernal.otto.core.daemon

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class OttoInstanceTest {
    private val files = DaemonFiles(os = HostOs.MacOs, userHome = "/Users/ada")

    @Test
    fun `the first Otto keeps its names, another one has its own`() {
        val second = OttoInstance("2")

        assertEquals(
            listOf("otto", "Otto", ".config/otto"),
            OttoInstance().run { listOf(ownName, title, configFolder) },
        )
        assertEquals(
            listOf("otto-2", "Otto 2", ".config/otto-2"),
            listOf(second.ownName, second.title, second.configFolder),
        )
    }

    @Test
    fun `the second one's app talks to the second one's daemon`() {
        val endpoint = DaemonEndpoint.of(
            os = HostOs.MacOs,
            files = files,
            socketOverride = null,
            instance = OttoInstance("2"),
        )

        assertEquals(DaemonEndpoint.Unix(File("/Users/ada/.config/otto-2/daemon.sock")), endpoint)
    }

    @Test
    fun `a name that is none is never taken for the first`() {
        listOf("", "../otto", "Two", "2 2", "a".repeat(13)).forEach { name ->
            assertFailsWith<IllegalArgumentException>(name) { OttoInstance(name) }
        }
    }
}
