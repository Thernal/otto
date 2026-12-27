package io.thernal.otto.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.DefaultWindowExceptionHandlerFactory
import androidx.compose.ui.window.WindowExceptionHandler
import androidx.compose.ui.window.WindowExceptionHandlerFactory
import io.thernal.otto.core.daemon.HostOs
import io.thernal.otto.core.daemon.OttoInstance
import java.io.File
import kotlin.time.Clock

/**
 * What broke the app, kept: a window's exception — which Compose shows in a dialog and then closes the window — or
 * a thread's, appended with its time and whole stack trace to the system's log folder ([crashLogFile]). Launched from
 * its icon the app has no terminal, so without it a crash leaves nothing to read.
 */
internal class CrashLog(private val file: File = crashLogFile()) {
    fun write(throwable: Throwable, where: String) {
        runCatching {
            file.parentFile?.mkdirs()
            file.appendText("${Clock.System.now()} $where\n${throwable.stackTraceToString()}\n")
        }
    }

    /** Every thread's uncaught exception is written first, then handled as before. */
    fun watchThreads() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            write(throwable, where = "thread ${thread.name}")
            before?.uncaughtException(thread, throwable) ?: throwable.printStackTrace()
        }
    }

    /** A window's exceptions are written, then Compose's own handling follows: its dialog, the window closed. */
    @OptIn(ExperimentalComposeUiApi::class)
    fun windows(): WindowExceptionHandlerFactory = WindowExceptionHandlerFactory { window ->
        val shown = DefaultWindowExceptionHandlerFactory.exceptionHandler(window)
        WindowExceptionHandler { throwable ->
            write(throwable, where = "window ${(window as? java.awt.Frame)?.title ?: window.name}")
            shown.onException(throwable)
        }
    }
}

/**
 * `desktop.log` where [os] keeps logs: `~/Library/Logs/Otto` on a Mac, `%LOCALAPPDATA%\Otto\Logs` on Windows, and on a
 * Linux `$XDG_STATE_HOME/otto` or `~/.local/state/otto`.
 */
internal fun crashLogFile(
    os: HostOs = HostOs.current,
    home: String = System.getProperty("user.home"),
    env: (String) -> String? = System::getenv,
    instance: OttoInstance = OttoInstance.current,
): File {
    val folder = when (os) {
        HostOs.MacOs -> File(home, "Library/Logs/${instance.title}")
        HostOs.Windows -> File(env("LOCALAPPDATA")?.let(::File) ?: File(home, "AppData/Local"), "${instance.title}/Logs")
        HostOs.Linux -> File(env("XDG_STATE_HOME")?.let(::File)?.takeIf(File::isAbsolute) ?: File(home, ".local/state"), instance.ownName)
    }
    return File(folder, "desktop.log")
}
