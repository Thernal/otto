package io.thernal.otto.core.daemon

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Where the daemon lives in WSL2: the home folder of the first distribution (the default one comes first) that holds
 * the daemon's `link.json`. `OTTO_WSL_HOME` (`\\wsl$\Ubuntu\home\ada`) names it outright. A found place is kept; a
 * search that finds none is not repeated for [retryMs], since each one starts `wsl.exe`.
 */
class WslSearch(
    private val override: String? = System.getenv("OTTO_WSL_HOME"),
    private val wsl: (List<String>) -> ByteArray? = ::runWsl,
    private val hasLink: (WslLocation) -> Boolean = { File(it.windowsPath("~/$LINK_PATH")).isFile },
    private val retryMs: Long = RETRY_MS,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private var found: WslLocation? = null
    private var missedAt: Long? = null

    /** The daemon's home, or `null` while no distribution has a daemon. */
    @Synchronized
    fun find(): WslLocation? {
        override?.let(WslLocation::parse)?.let { return it }
        found?.let { return it }
        val missed = missedAt
        if (missed != null && now() - missed < retryMs) {
            return null
        }
        found = search()
        missedAt = now().takeIf { found == null }
        return found
    }

    private fun search(): WslLocation? = distributions().firstNotNullOfOrNull { name ->
        val home = wsl(listOf("-d", name, "-e", "printenv", "HOME"))?.let(::decode)?.trim()
        home?.takeIf { it.startsWith("/") }
            ?.let { WslLocation(root = "\\\\wsl$\\$name", home = it) }
            ?.takeIf(hasLink)
    }

    private fun distributions(): List<String> =
        wsl(listOf("-l", "-q"))?.let(::decode)?.lines()?.map(String::trim)?.filter(String::isNotEmpty).orEmpty()

    /** `wsl.exe` writes its own lists in UTF-16, and a Linux program's output in UTF-8. */
    private fun decode(bytes: ByteArray): String {
        val charset = Charsets.UTF_16LE.takeIf { bytes.contains(0) } ?: Charsets.UTF_8
        return bytes.toString(charset).removePrefix("﻿")
    }

    private companion object {
        const val RETRY_MS = 30_000L
    }
}

private const val LINK_PATH = ".config/otto/link.json"
private const val TIMEOUT_SECONDS = 15L

/** What `wsl.exe` [args] wrote, or `null` when there is no WSL, it failed or it took too long. */
private fun runWsl(args: List<String>): ByteArray? = runCatching {
    // The output goes to a file, so a full pipe cannot hold the process past the time limit.
    val output = File.createTempFile("otto-wsl", ".out")
    try {
        val process = ProcessBuilder(listOf("wsl.exe") + args)
            .redirectOutput(output)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val isDone = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        if (!isDone) {
            process.destroyForcibly()
        }
        output.readBytes().takeIf { isDone && process.exitValue() == 0 }
    } finally {
        output.delete()
    }
}.getOrNull()
