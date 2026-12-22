package io.thernal.otto.desktop.desk

import com.composables.icons.lucide.AppWindow
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide

/** The About section of Settings: this app's version, and what closing the window does. */
internal fun deskAboutSection(desk: DeskState): DeskSettingsSection {
    return DeskSettingsSection(
        title = "About",
        rows = listOf(
            DeskSettingsRow(icon = Lucide.Info, title = "Version", text = desk.appVersion ?: "Development build"),
            DeskSettingsRow(
                icon = Lucide.AppWindow,
                title = "Window",
                text = "Closing the window keeps Otto running in the tray and the Dock",
            ),
        ),
    )
}
