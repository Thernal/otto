package io.thernal.otto.core.daemon

import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class SocketChoiceTest {
    private val folder = Files.createTempDirectory("otto").toFile()

    @Test
    fun `the system is read from os name`() {
        assertEquals(HostOs.MacOs, HostOs.of("Mac OS X"))
        assertEquals(HostOs.Windows, HostOs.of("Windows 11"))
        assertEquals(HostOs.Linux, HostOs.of("Linux"))
    }

    @Test
    fun `a Mac and a Linux take the Unix socket, OTTO_SOCKET over it`() {
        listOf(HostOs.MacOs, HostOs.Linux).forEach { os ->
            val files = DaemonFiles(os, userHome = "/home/ada")
            val chosen = DaemonEndpoint.of(os, files, socketOverride = null)
            assertEquals(DaemonEndpoint.Unix(File("/home/ada/.config/otto/daemon.sock")), chosen)
            assertEquals(
                DaemonEndpoint.Unix(File("/run/d.sock")),
                DaemonEndpoint.of(os, files, socketOverride = "/run/d.sock"),
            )
        }
    }

    @Test
    fun `Windows takes the link into WSL2`() {
        val files = DaemonFiles(HostOs.Windows, userHome = folder.path)
        assertIs<DaemonEndpoint.Link>(DaemonEndpoint.of(HostOs.Windows, files, socketOverride = "/run/d.sock"))
    }

    @Test
    fun `the daemon's paths are read inside WSL2 on Windows alone`() {
        val ubuntu = WslLocation(root = "\\\\wsl$\\Ubuntu", home = "/home/ada")
        val windows = DaemonFiles(HostOs.Windows, userHome = "C:\\Users\\ada", wsl = { ubuntu })
        assertEquals(
            "\\\\wsl$\\Ubuntu\\home\\ada\\.config\\otto\\link.json",
            ubuntu.windowsPath("~/.config/otto/link.json"),
        )
        assertEquals(File("\\\\wsl$\\Ubuntu\\home\\ada\\a.md"), windows.file("~/a.md"))
        assertEquals(File("\\\\wsl$\\Ubuntu\\tmp\\a.md"), windows.file("/tmp/a.md"))
        assertEquals(File("C:\\Users\\ada\\a.md"), windows.file("C:\\Users\\ada\\a.md"))
        assertEquals(
            File("/home/ada/a.md"),
            DaemonFiles(HostOs.Linux, userHome = "/home/ada", wsl = { ubuntu }).file("~/a.md"),
        )
    }

    @Test
    fun `a WSL path names its distribution and home`() {
        assertEquals(WslLocation("\\\\wsl$\\Ubuntu", "/home/ada"), WslLocation.parse("\\\\wsl$\\Ubuntu\\home\\ada"))
        assertEquals(
            WslLocation("\\\\wsl.localhost\\Debian", "/root"),
            WslLocation.parse("\\\\wsl.localhost\\Debian\\root\\"),
        )
        assertNull(WslLocation.parse("C:\\Users\\ada"))
        assertNull(WslLocation.parse("\\\\wsl$"))
    }

    @Test
    fun `the first distribution with a daemon is found, kept, and a miss waits before the next search`() {
        var calls = 0
        var time = 0L
        var isLinked = false
        val search = WslSearch(
            override = null,
            wsl = { args ->
                calls++
                if (args.first() == "-l") {
                    "docker-desktop\r\nUbuntu\r\n".toByteArray(
                        Charsets.UTF_16LE,
                    )
                } else {
                    "/home/${args[1]}\n".toByteArray()
                }
            },
            hasLink = { isLinked && it.root.endsWith("Ubuntu") },
            retryMs = 100,
            now = { time },
        )
        assertNull(search.find())
        val afterMiss = calls
        isLinked = true
        assertNull(search.find())
        assertEquals(afterMiss, calls)
        time = 100
        assertEquals(WslLocation("\\\\wsl$\\Ubuntu", "/home/Ubuntu"), search.find())
        val afterFound = calls
        search.find()
        assertEquals(afterFound, calls)
    }

    @Test
    fun `OTTO_WSL_HOME names the home without a search`() {
        val search = WslSearch(override = "\\\\wsl$\\Ubuntu\\home\\ada", wsl = { error("not asked") })
        assertEquals(WslLocation("\\\\wsl$\\Ubuntu", "/home/ada"), search.find())
    }

    @Test
    fun `the link sends the token first and then the request`() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val lines = mutableListOf<String>()
        val serving = thread(isDaemon = true) {
            server.accept().use { client ->
                val reader = client.getInputStream().bufferedReader()
                repeat(2) { lines += reader.readLine() }
                client.getOutputStream().write("{\"reply\":\"done\",\"message\":\"Quiet Heron\"}\n".toByteArray())
            }
        }
        val file = folder.resolve(
            "link.json",
        ).apply { writeText("""{"port":${server.localPort},"token":"secret-token"}""") }
        assertEquals("Quiet Heron", Daemon(DaemonEndpoint.Link { file }).name())
        serving.join()
        server.close()
        assertEquals("""{"token":"secret-token"}""", lines[0])
        assertTrue("\"op\":\"name\"" in lines[1])
    }

    @Test
    fun `a refused token is the daemon's reason`() = runBlocking {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            server.accept().use { client ->
                val reader = client.getInputStream().bufferedReader()
                repeat(2) { reader.readLine() }
                client.getOutputStream().write(
                    "{\"reply\":\"rejected\",\"reason\":\"the link's token is wrong\"}\n".toByteArray(),
                )
            }
        }
        val file = folder.resolve("link.json").apply { writeText("""{"port":${server.localPort},"token":"old"}""") }
        val problem = assertFailsWith<DaemonException> { Daemon(DaemonEndpoint.Link { file }).name() }
        server.close()
        assertEquals("the link's token is wrong", problem.message)
    }

    @Test
    fun `with no link file or a broken one there is no daemon, and the token is not quoted`() {
        val missing = folder.resolve("none.json")
        assertFalse(Daemon(DaemonEndpoint.Link { missing }).isPresent())
        val broken = folder.resolve("broken.json").apply { writeText("""{"token":"secret-token" """) }
        val problem = assertFailsWith<DaemonException> { DaemonEndpoint.Link { broken }.open() }
        assertFalse("secret-token" in problem.message.orEmpty())
    }
}
